package me.whereareiam.anvil.edition.java.physics.geometry;

import me.whereareiam.anvil.edition.java.physics.geometry.type.Axis;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoxTest {
	private static final Box BLOCK = new Box(new Vector(0, 0, 0), new Vector(1, 1, 1));

	@Test
	void ordersItsCornersWhicheverWayTheyAreGiven() {
		Box box = new Box(new Vector(2, -1, 5), new Vector(-3, 4, 1));

		assertEquals(new Box(new Vector(-3, -1, 1), new Vector(2, 4, 5)), box);
		assertEquals(-3, box.min(Axis.X));
		assertEquals(-1, box.min(Axis.Y));
		assertEquals(1, box.min(Axis.Z));
		assertEquals(2, box.max(Axis.X));
		assertEquals(4, box.max(Axis.Y));
		assertEquals(5, box.max(Axis.Z));
	}

	@Test
	void buildsAnEntitysBoxWithHalfItsWidthAsAFloat() {
		Box player = Box.at(new Vector(10.5, 64, -2.5), 0.6F, 1.8F);
		double half = 0.6F / 2.0F;

		assertEquals(10.5 - half, player.minX);
		assertEquals(10.5 + half, player.maxX);
		assertEquals(-2.5 - half, player.minZ);
		assertEquals(64, player.minY);
		assertEquals(64 + (double) 1.8F, player.maxY);
		assertNotEquals(10.8, player.maxX);
	}

	@Test
	void stretchesOnlyTheFacesInTheDirectionOfAMovement() {
		assertEquals(new Box(new Vector(-0.5, 0, 0), new Vector(1, 3, 1)), BLOCK.expandTowards(-0.5, 2, 0));
		assertEquals(BLOCK.expandTowards(-0.5, 2, 0), BLOCK.expandTowards(new Vector(-0.5, 2, 0)));
	}

	@Test
	void movesGrowsAndShrinksOnEverySide() {
		assertEquals(new Box(new Vector(1, 2, 3), new Vector(2, 3, 4)), BLOCK.move(1, 2, 3));
		assertEquals(BLOCK.move(1, 2, 3), BLOCK.move(new Vector(1, 2, 3)));
		assertEquals(new Box(new Vector(-1, -1, -1), new Vector(2, 2, 2)), BLOCK.inflate(1));
		assertEquals(new Box(new Vector(0.25, 0.25, 0.25), new Vector(0.75, 0.75, 0.75)), BLOCK.deflate(0.25));
	}

	@Test
	void holdsBothBoxesInTheirUnion() {
		Box far = new Box(new Vector(3, -2, 0.5), new Vector(4, 0.5, 0.75));

		assertEquals(new Box(new Vector(0, -2, 0), new Vector(4, 1, 1)), BLOCK.union(far));
		assertEquals(BLOCK.union(far), far.union(BLOCK));
	}

	@Test
	void overlapsOnlyWithAVolumeAndNotAtTouchingFaces() {
		assertTrue(BLOCK.intersects(BLOCK.move(0.5, 0.5, 0.5)));
		assertFalse(BLOCK.intersects(BLOCK.move(1, 0, 0)));
		assertFalse(BLOCK.intersects(BLOCK.move(0, -1, 0)));
		assertFalse(BLOCK.intersects(BLOCK.move(0.5, 0.5, 2)));
	}

	@Test
	void measuresTheAverageEdgeLength() {
		assertEquals(1, BLOCK.size());
		assertEquals(2, new Box(new Vector(0, 0, 0), new Vector(1, 2, 3)).size());
	}
}
