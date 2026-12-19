package me.whereareiam.anvil.edition.java.physics.world;

import me.whereareiam.anvil.edition.java.physics.TestEntity;
import me.whereareiam.anvil.edition.java.physics.TestWorld;
import me.whereareiam.anvil.edition.java.physics.living.LivingSimulation;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the collision shapes the blocks give an entity.
 */
class CollisionsTest {
	@Test
	void standsOnScaffoldingAndSinksThroughItWhileItsShiftKeyIsDown() {
		TestWorld world = new TestWorld("1.21.11").join().load(0, 0).floor(0, 15, 60, 0, 15, Key.minecraft("stone"));
		for (int y = 61; y < 65; y++) world.set(8, y, 8, Key.minecraft("scaffolding"));
		LivingSimulation entity = TestEntity.living(world.send(), 8.5, 66.0, 8.5);

		for (int tick = 0; tick < 20; tick++) entity.tick();
		assertEquals(65.0, entity.body().position().y);
		assertTrue(entity.body().onGround());

		entity.body().shiftKeyDown(true);
		for (int tick = 0; tick < 80; tick++) entity.tick();
		assertEquals(61.0, entity.body().position().y, 1.0E-6);
	}

	@Test
	void sinksIntoPowderSnowUnlessItFellFarOntoIt() {
		TestWorld world = new TestWorld("1.21.11").join().load(0, 0).floor(0, 15, 60, 0, 15, Key.minecraft("stone"))
				.floor(0, 15, 61, 0, 15, Key.minecraft("powder_snow")).send();
		LivingSimulation stepping = TestEntity.living(world, 4.5, 62.0, 4.5);
		LivingSimulation falling = TestEntity.living(world, 12.5, 70.0, 12.5);
		boolean landedOnTheSnow = false;

		for (int tick = 0; tick < 60; tick++) {
			stepping.tick();
			falling.tick();
			landedOnTheSnow |= falling.body().onGround() && falling.body().position().y == 61.0 + 0.9F;
		}

		assertTrue(stepping.body().position().y < 62.0, "the entity sank to " + stepping.body().position());
		assertTrue(landedOnTheSnow, "the fall landed on the snow's falling shape");
	}
}
