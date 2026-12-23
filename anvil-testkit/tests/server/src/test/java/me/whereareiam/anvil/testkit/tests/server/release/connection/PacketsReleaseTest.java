package me.whereareiam.anvil.testkit.tests.server.release.connection;

import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.capability.packets.PacketRecording;
import me.whereareiam.anvil.capability.packets.PacketTap;
import me.whereareiam.anvil.capability.packets.Packets;
import me.whereareiam.anvil.capability.packets.model.PacketMask;
import me.whereareiam.anvil.capability.packets.model.PacketSelection;
import me.whereareiam.anvil.capability.packets.model.RecordedPackets;
import me.whereareiam.anvil.capability.packets.model.TappedPacket;
import me.whereareiam.anvil.capability.worlds.Worlds;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundFrame;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundBlockUpdate;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.world.model.BlockPosition;
import me.whereareiam.anvil.testkit.tests.server.fixture.FixtureServer;
import me.whereareiam.anvil.testkit.tests.server.release.Release;
import me.whereareiam.anvil.testkit.tests.server.release.TestedRelease;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Taps and records the packets the server sends the player: the console moves the player to a far column, whose
 * chunk a tap waits for, places a block beside it and removes it again, which every release sends as a block update among
 * the many the world's own activity sends.
 * A recording made meanwhile keeps the chunk columns as their bytes alone, while the chunk tap gets their values.
 */
@Release
class PacketsReleaseTest {
	private static final Duration TIMEOUT = Duration.ofSeconds(10);
	/**
	 * The coordinate, east and south, of the column the player moves to, which no chunk it joined with holds.
	 */
	private static final int FAR = 1600;

	@Test
	void tapsTheBlockUpdatesOfABlockPlacedAndRemovedInOrder(ScenarioContext anvil) {
		FixtureServer server = new FixtureServer(anvil);
		SimulatedPlayer player = server.join();
		Packets packets = player.capability(Packets.class);

		BlockPosition block = loadedBlock(anvil, server, player);
		try (PacketTap tap = packets.tap(PacketSelection.of(ClientboundBlockUpdate.class))) {
			server.console(setblock(block, "minecraft:glass"));
			ClientboundBlockUpdate placed = tap.received(ClientboundBlockUpdate.class, at(block), TIMEOUT);
			server.console(setblock(block, "minecraft:air"));
			ClientboundBlockUpdate removed = tap.received(ClientboundBlockUpdate.class, at(block), TIMEOUT);

			assertNotEquals(0, placed.change().blockState());
			assertEquals(0, removed.change().blockState());
		}
	}

	@Test
	void recordsEveryPacketWithItsBytesAndReadsBackTheSameStream(ScenarioContext anvil, @TempDir Path directory)
			throws Exception {
		FixtureServer server = new FixtureServer(anvil);
		SimulatedPlayer player = server.join();
		Packets packets = player.capability(Packets.class);

		RecordedPackets recorded;
		try (PacketRecording recording = packets.record(); PacketTap tap = packets.tap(PacketSelection.every())) {
			BlockPosition block = loadedBlock(anvil, server, player);
			server.console(setblock(block, "minecraft:glass"));
			tap.received(ClientboundBlockUpdate.class, at(block), TIMEOUT);
			recorded = recording.stop();
			assertSequenced(tap.history());
			assertTrue(tap.history().stream().noneMatch(packet -> packet.packet(ClientboundLevelChunkWithLight.class)
					.isPresent()), "A tap of every packet received a chunk's value");
		}

		assertTrue(recorded.frames().stream().noneMatch(frame -> frame.packet()
						.filter(ClientboundLevelChunkWithLight.class::isInstance).isPresent()),
				"The recording kept a chunk's value, though a chunk tap was open");

		List<ClientboundFrame> updates = recorded.frames().stream()
				.filter(frame -> frame.packet().filter(ClientboundBlockUpdate.class::isInstance).isPresent())
				.toList();
		assertTrue(updates.stream().allMatch(frame -> frame.size() > 0), "A recorded frame has no bytes");
		assertEquals(TestedRelease.version().toString(), recorded.header().minecraft());

		Path file = directory.resolve("recording.packets.jsonl.gz");
		packets.write(recorded, file);
		RecordedPackets read = packets.read(file);
		assertEquals(recorded, read);
		assertTrue(packets.compare(recorded, read, PacketMask.strict()).isEmpty());
	}

	/**
	 * Moves the player along the flat ground to a column far from where it joined and waits for the chunk of that
	 * column, which a tap sees arrive, so the server sends the client the updates of a block in it, which lies above the
	 * ground beside the player.
	 */
	private static BlockPosition loadedBlock(ScenarioContext anvil, FixtureServer server, SimulatedPlayer player) {
		Worlds worlds = anvil.processes().server("server").capability(Worlds.class);
		int ground = (int) worlds.location(player).orElseThrow().y();
		Packets packets = player.capability(Packets.class);
		try (PacketTap chunks = packets.tap(PacketSelection.of(ClientboundLevelChunkWithLight.class))) {
			server.console("tp " + player.name() + " " + FAR + " " + ground + " " + FAR);
			chunks.received(ClientboundLevelChunkWithLight.class, chunk -> chunk.position().x() == FAR / 16
					&& chunk.position().z() == FAR / 16, TIMEOUT);
		}

		return BlockPosition.builder().x(FAR + 1).y(ground + 1).z(FAR + 1).build();
	}

	private static String setblock(BlockPosition block, String state) {
		return "setblock " + block.x() + " " + block.y() + " " + block.z() + " " + state;
	}

	private static Predicate<ClientboundBlockUpdate> at(BlockPosition block) {
		return update -> update.change().position().equals(block);
	}

	private static void assertSequenced(List<TappedPacket> history) {
		for (int index = 0; index < history.size(); index++)
			assertEquals(index, history.get(index).sequence());
	}
}
