package me.whereareiam.anvil.testkit.tests.server.release.world;

import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.capability.world.World;
import me.whereareiam.anvil.capability.world.block.BlockQuery;
import me.whereareiam.anvil.capability.world.block.BlockView;
import me.whereareiam.anvil.capability.world.block.model.Block;
import me.whereareiam.anvil.capability.world.block.model.BlockPosition;
import me.whereareiam.anvil.capability.world.exception.UnknownBlockNameException;
import me.whereareiam.anvil.capability.world.level.model.ChunkPosition;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.testkit.tests.server.fixture.FixtureServer;
import me.whereareiam.anvil.testkit.tests.server.release.Release;
import me.whereareiam.anvil.testkit.tests.server.release.TestedRelease;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Reads the blocks the player's client knows: a block of a chunk the server never sent it is unknown, and becomes
 * known once the player goes there and the server sends its chunk. A release whose block states Anvil has no names for
 * yet knows the block by its state alone.
 */
@Release
class WorldReleaseTest {
	private static final Duration TIMEOUT = Duration.ofSeconds(30);
	private static final String UNNAMED_BLOCKS = "26.2";
	private static final int AIR = 0;
	private static final BlockPosition FAR = new BlockPosition(20_000, 100, 20_000);

	@Test
	void knowsABlockOfAChunkItLackedOnceTheServerSendsIt(ScenarioContext anvil) {
		FixtureServer server = new FixtureServer(anvil);
		SimulatedPlayer player = server.join();
		BlockView blocks = player.capability(World.class).blocks();
		String at = FAR.x() + " " + FAR.y() + " " + FAR.z();

		assertEquals(Optional.empty(), blocks.block(FAR));
		assertFalse(blocks.isLoaded(ChunkPosition.containing(FAR)));

		server.console("forceload add " + FAR.x() + " " + FAR.z());
		try {
			server.console("setblock " + at + " minecraft:gold_block");
			server.console("tp " + player.name() + " " + FAR.x() + " " + (FAR.y() + 1) + " " + FAR.z());

			Block gold = blocks.until(FAR, BlockQuery.any(), TIMEOUT);

			assertEquals(FAR, gold.position());
			assertNotEquals(AIR, gold.state());
			if (TestedRelease.isAtLeast(UNNAMED_BLOCKS)) assertThrows(UnknownBlockNameException.class, gold::name);
			else assertEquals(Key.minecraft("gold_block"), gold.name());
		} finally {
			server.console("setblock " + at + " minecraft:air");
			server.console("forceload remove " + FAR.x() + " " + FAR.z());
		}
	}
}
