package me.whereareiam.anvil.testkit.tests.server.platform;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.wait.model.Condition;
import me.whereareiam.anvil.capability.dispatch.Dispatch;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.packets.PacketTap;
import me.whereareiam.anvil.capability.packets.Packets;
import me.whereareiam.anvil.capability.packets.model.PacketSelection;
import me.whereareiam.anvil.capability.players.PlayerWatch;
import me.whereareiam.anvil.capability.players.Players;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.capability.ticks.Pacing;
import me.whereareiam.anvil.capability.ticks.Ticks;
import me.whereareiam.anvil.capability.ticks.type.TickPace;
import me.whereareiam.anvil.capability.world.DimensionWatch;
import me.whereareiam.anvil.capability.world.World;
import me.whereareiam.anvil.capability.worlds.WorldChangeWatch;
import me.whereareiam.anvil.capability.worlds.Worlds;
import me.whereareiam.anvil.capability.worlds.model.ServerWorld;
import me.whereareiam.anvil.capability.worlds.model.WorldCreation;
import me.whereareiam.anvil.capability.worlds.model.WorldLocation;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundForgetLevelChunk;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.ChunkPosition;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.text.model.SpanStyle;
import me.whereareiam.anvil.player.api.text.model.Text;
import me.whereareiam.anvil.player.api.text.model.TextColor;
import me.whereareiam.anvil.player.api.text.model.TextSpan;
import me.whereareiam.anvil.testkit.tests.server.fixture.LiveScenarios;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Logs a player in on every NeoForge release, which loads no fixture plugin, drives it with vanilla commands,
 * including a styled message that must arrive with its styles, and moves it to the nether through the release's own
 * part of the worlds capability. It also waits for the server's ticks and runs them at the fastest pace.
 */
class NeoForgeServerSystemTest {
	private static final int FAR = 4_000;

	@TestFactory
	Stream<DynamicTest> runsEveryNeoForgeRelease() {
		return PlatformSelection.select(CompatibilityScenarioFactory.neoForgeScenarios()).stream()
				.map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> verify(scenario)));
	}

	private void verify(AnvilScenario scenario) {
		EngineOptions options = EngineOptions.builder().eulaAccepted(true).build();
		try (ScenarioEngine engine = AnvilLauncher.create(options); var context = LiveScenarios.start(engine, scenario)) {
			SimulatedPlayer alice = context.players().create("Alice");
			Session session = alice.capability(Session.class);
			Messages messages = alice.capability(Messages.class);
			Players players = context.processes().server("server").capability(Players.class);
			Dispatch dispatch = context.processes().server("server").capability(Dispatch.class);
			PlayerWatch arrivals = players.watch();

			session.connect();
			session.connected(Duration.ofSeconds(30));
			assertEquals("Alice", arrivals.joined(alice, Duration.ofSeconds(10)).profile().username());

			assertTrue(dispatch.execute("tellraw Alice [\"anvil:\",{\"text\":\"neoforge\",\"color\":\"gold\","
					+ "\"bold\":true,\"insertion\":\"neoforge\"}]"));
			Text message = messages.received("anvil:neoforge", Duration.ofSeconds(10));
			assertEquals(List.of(
					new TextSpan("anvil:", SpanStyle.NONE),
					new TextSpan("neoforge", SpanStyle.builder().color(TextColor.GOLD).bold(true).insertion("neoforge").build())
			), message.spans());

			Worlds worlds = context.processes().server("server").capability(Worlds.class);
			World world = alice.capability(World.class);
			// NeoForge lists its levels in an order of its own after the main world, which changed in 26.1.
			List<String> keys = worlds.worlds().stream().map(ServerWorld::key).toList();
			assertEquals("minecraft:overworld", keys.getFirst());
			assertEquals(Set.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"), Set.copyOf(keys));
			assertEquals(Optional.of(Key.minecraft("overworld")), world.dimension());
			WorldChangeWatch changes = worlds.watch();
			DimensionWatch dimensions = world.dimensions();
			worlds.send(alice, WorldLocation.builder().world("minecraft:the_nether").x(0.5).y(140).z(0.5).build());
			changes.changed(alice, "minecraft:the_nether", Duration.ofSeconds(10));
			dimensions.entered(Key.minecraft("the_nether"), Duration.ofSeconds(10));
			assertEquals("minecraft:the_nether", worlds.location(alice).orElseThrow().world());
			assertThrows(UnsupportedOperationException.class,
					() -> worlds.create(WorldCreation.builder().key("anvil_neoforge").build()));
			assertThrows(UnsupportedOperationException.class, () -> worlds.load("anvil_neoforge"));
			assertThrows(UnsupportedOperationException.class, () -> worlds.unload("the_end"));
			assertThrows(UnsupportedOperationException.class, () -> worlds.delete("the_end"));
			worlds.send(alice, "minecraft:overworld");
			dimensions.entered(Key.minecraft("overworld"), Duration.ofSeconds(10));

			verifyTeleportMovesTheChunks(alice, dispatch);
			verifyTicks(context.processes().server("server").capability(Ticks.class));

			assertTrue(dispatch.execute("kick Alice anvil:kicked"));
			assertEquals("anvil:kicked", session.kicked());
			assertFalse(session.state().connected());
			arrivals.left(alice, Duration.ofSeconds(10));
			assertEquals(List.of(), players.online());
		}
	}

	/**
	 * Teleports Alice to land nobody has loaded and checks that the server keeps her new chunk once the teleport's own
	 * short ticket ends. The server moves a player's chunks only for a move it accepts, so the client must accept the
	 * teleport before its movement reports the new position, as the vanilla client does; a move that arrives first is
	 * dropped, and the server forgets the chunk the player stands in.
	 */
	private void verifyTeleportMovesTheChunks(SimulatedPlayer alice, Dispatch dispatch) {
		ChunkPosition target = ChunkPosition.containing(FAR, FAR);
		PacketSelection chunks = PacketSelection.of(ClientboundLevelChunkWithLight.class, ClientboundForgetLevelChunk.class);
		// Alice stands in the air there, which only a creative player may do.
		assertTrue(dispatch.execute("gamemode creative Alice"));
		try (PacketTap tap = alice.capability(Packets.class).tap(chunks)) {
			assertTrue(dispatch.execute("tp Alice " + FAR + ".5 160 " + FAR + ".5"));
			tap.received(ClientboundLevelChunkWithLight.class, chunk -> chunk.position().equals(target),
					Duration.ofSeconds(30));
			tap.neverReceived(ClientboundForgetLevelChunk.class, forget -> forget.position().equals(target),
					Duration.ofSeconds(3));
		}
	}

	/**
	 * Waits for the server's ticks, runs a minute of game time at the fastest pace, which takes far less than a minute,
	 * waits there until a condition holds, gives the server its normal pace back, and gives up on a condition that
	 * never holds, naming what it saw last.
	 */
	private void verifyTicks(Ticks ticks) {
		long before = ticks.tick();
		ticks.await(20, Duration.ofSeconds(10));
		assertTrue(ticks.tick() >= before + 20);

		try (Pacing fast = ticks.pace(TickPace.fastest())) {
			long started = System.nanoTime();
			ticks.await(1_200, Duration.ofSeconds(60));
			assertTrue(Duration.ofNanos(System.nanoTime() - started).compareTo(Duration.ofSeconds(30)) < 0,
					"1200 ticks at the fastest pace took less than half of the minute they last");

			long target = ticks.tick() + 600;
			long reached = ticks.until(Condition.of("the server ran 600 more ticks", ticks::tick, tick -> tick >= target),
					Duration.ofSeconds(60));
			assertTrue(reached >= target);
		}

		long started = System.nanoTime();
		ticks.await(20, Duration.ofSeconds(10));
		assertTrue(Duration.ofNanos(System.nanoTime() - started).compareTo(Duration.ofMillis(800)) > 0,
				"the server ran 20 ticks at its normal pace again, which takes about a second");
		IllegalStateException never = assertThrows(IllegalStateException.class, () -> ticks.until(
				Condition.of("the impossible happens", () -> "nothing yet", seen -> false), Duration.ofSeconds(1)));
		assertTrue(never.getMessage().endsWith("waiting until the impossible happens; last seen: nothing yet"),
				never.getMessage());
	}
}
