package me.whereareiam.anvil.edition.java.data.block.model;

import me.whereareiam.anvil.edition.java.data.block.model.collision.CollisionShape;
import me.whereareiam.anvil.edition.java.data.block.model.movement.BlockMovement;
import me.whereareiam.anvil.edition.java.data.block.type.BlockKind;
import me.whereareiam.anvil.edition.java.data.block.type.BlockPropertyType;
import me.whereareiam.anvil.edition.java.data.block.type.CollisionKind;
import me.whereareiam.anvil.edition.java.data.block.type.FluidType;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockStateTest {
	private final BlockType leaves = BlockType.builder()
			.id(2).name(Key.minecraft("oak_leaves")).minStateId(0).maxStateId(27).defaultStateId(27)
			.property(new BlockProperty("distance", BlockPropertyType.INT, List.of("1", "2", "3", "4", "5", "6", "7")))
			.property(new BlockProperty("persistent", BlockPropertyType.BOOL, List.of("true", "false")))
			.property(new BlockProperty("waterlogged", BlockPropertyType.BOOL, List.of("true", "false")))
			.kind(BlockKind.OTHER).collision(CollisionKind.FIXED)
			.movement(BlockMovement.builder().friction(0.6F).speedFactor(1.0F).jumpFactor(1.0F).build())
			.build();

	@Test
	void readsABooleanPropertyAsAFlag() {
		BlockState state = state(0);

		assertTrue(state.flag("persistent"));
		assertTrue(state.flag("waterlogged"));
		assertFalse(state(3).flag("persistent"));
		assertFalse(state.flag("lit"));
	}

	@Test
	void readsAnIntegerPropertyAsANumber() {
		assertEquals(OptionalInt.of(1), state(0).number("distance"));
		assertEquals(OptionalInt.of(7), state(27).number("distance"));
		assertEquals(OptionalInt.empty(), state(0).number("age"));
	}

	@Test
	void refusesToReadAPropertyAsAnotherKind() {
		BlockState state = state(0);

		assertThrows(IllegalStateException.class, () -> state.flag("distance"));
		assertThrows(IllegalStateException.class, () -> state.number("persistent"));
	}

	@Test
	void refusesAValueThePropertyDoesNotTake() {
		BlockProperty distance = leaves.property("distance").orElseThrow();

		assertEquals(3, distance.number("3"));
		assertThrows(IllegalArgumentException.class, () -> distance.number("8"));
		assertThrows(IllegalArgumentException.class, () -> leaves.property("persistent").orElseThrow().flag("yes"));
	}

	private BlockState state(int id) {
		return new BlockState(id, leaves, leaves.propertiesAt(id), CollisionShape.EMPTY, FluidType.NONE);
	}
}
