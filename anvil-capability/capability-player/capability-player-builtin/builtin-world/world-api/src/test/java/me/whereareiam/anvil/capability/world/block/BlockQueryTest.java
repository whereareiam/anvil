package me.whereareiam.anvil.capability.world.block;

import me.whereareiam.anvil.capability.world.exception.UnknownBlockNameException;
import me.whereareiam.anvil.capability.world.model.block.Block;
import me.whereareiam.anvil.capability.world.model.block.BlockIdentity;
import me.whereareiam.anvil.capability.world.model.block.BlockPosition;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockQueryTest {
	private static final BlockPosition POSITION = new BlockPosition(1, 64, -3);
	private static final Block OPEN_DOOR = block(5000, new BlockIdentity(Key.minecraft("oak_door"),
			Map.of("half", "lower", "open", "true"), false));
	private static final Block CLOSED_DOOR = block(5001, new BlockIdentity(Key.minecraft("oak_door"),
			Map.of("half", "lower", "open", "false"), false));
	private static final Block CAVE_AIR = block(12000, new BlockIdentity(Key.minecraft("cave_air"), Map.of(), true));
	private static final Block MODDED = block(30000, null);

	@Test
	void matchesANameWithoutNamespaceInMinecrafts() {
		assertTrue(BlockQuery.named(Key.minecraft("oak_door")).test(OPEN_DOOR));
		assertTrue(BlockQuery.named(Key.minecraft("oak_door")).test(OPEN_DOOR));
		assertFalse(BlockQuery.named(Key.of("example", "oak_door")).test(OPEN_DOOR));
		assertEquals("named minecraft:oak_door", BlockQuery.named(Key.minecraft("oak_door")).toString());
	}

	@Test
	void matchesPropertiesAirAndStates() {
		assertTrue(BlockQuery.withProperty("open", "true").test(OPEN_DOOR));
		assertFalse(BlockQuery.withProperty("open", "false").test(OPEN_DOOR));
		assertFalse(BlockQuery.withProperty("facing", "north").test(OPEN_DOOR));
		assertTrue(BlockQuery.air().test(CAVE_AIR));
		assertFalse(BlockQuery.air().test(OPEN_DOOR));
		assertTrue(BlockQuery.state(5000).test(OPEN_DOOR));
		assertFalse(BlockQuery.state(5001).test(OPEN_DOOR));
	}

	@Test
	void combinesQueriesAndDescribesWhatTheyExpect() {
		BlockQuery open = BlockQuery.named(Key.minecraft("oak_door")).and(BlockQuery.withProperty("half", "lower"))
				.and(BlockQuery.withProperty("open", "true"));
		BlockQuery either = BlockQuery.air().or(BlockQuery.state(5000));
		BlockQuery solid = BlockQuery.air().negate();

		assertTrue(open.test(OPEN_DOOR));
		assertFalse(open.test(CLOSED_DOOR));
		assertTrue(either.test(CAVE_AIR));
		assertTrue(either.test(OPEN_DOOR));
		assertTrue(solid.test(OPEN_DOOR));
		assertFalse(solid.test(CAVE_AIR));
		assertEquals("(named minecraft:oak_door and with half=lower) and with open=true", open.toString());
		assertEquals("not (air or in state 5000)", either.negate().toString());
		assertEquals("air and a condition", BlockQuery.air().and(Predicate.not(Block::air)).toString());
		assertEquals("a lit furnace", BlockQuery.matching("a lit furnace", block -> true).toString());
	}

	@Test
	void refusesToNameABlockKnownOnlyByItsState() {
		UnknownBlockNameException failure = assertThrows(UnknownBlockNameException.class,
				() -> BlockQuery.named(Key.minecraft("stone")).test(MODDED));

		assertSame(MODDED, failure.block());
		assertThrows(UnknownBlockNameException.class, () -> BlockQuery.withProperty("open", "true").test(MODDED));
		assertThrows(UnknownBlockNameException.class, () -> BlockQuery.air().test(MODDED));
		assertTrue(BlockQuery.state(30000).test(MODDED));
		assertTrue(BlockQuery.any().test(MODDED));
	}

	private static Block block(int state, BlockIdentity identity) {
		return new Block(POSITION, state, identity, 772);
	}
}
