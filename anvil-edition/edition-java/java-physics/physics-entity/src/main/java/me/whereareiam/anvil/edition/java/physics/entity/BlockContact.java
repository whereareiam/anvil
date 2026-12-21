package me.whereareiam.anvil.edition.java.physics.entity;

import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.edition.java.physics.geometry.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * How an entity touches the blocks, as vanilla's {@code Entity.move} and the blocks inside it leave it: whether it
 * stands on the ground and on which block, whether its movement hit a wall, how far it has fallen, and how a block it
 * is stuck in slows its next movement.
 *
 * <p>Not thread-safe; its owner serializes ticks and placements.</p>
 */
@Getter
@Setter
public final class BlockContact {
	private boolean onGround;
	private boolean onGroundNoBlocks;
	/**
	 * The block the entity stands on ({@code mainSupportingBlockPos}), from 1.20.
	 */
	private int @Nullable [] supportingBlock;
	private boolean horizontalCollision;
	private boolean minorHorizontalCollision;
	/**
	 * How far the entity has fallen since it last stood on the ground; before 1.21.5 the client keeps it as a float.
	 */
	private double fallDistance;
	/**
	 * The factors of the next movement, set by a block that slows the entity inside it ({@code stuckSpeedMultiplier}).
	 */
	private @NotNull Vector stuckSpeedMultiplier = Vector.ZERO;

	/**
	 * Resets the fall distance, as landing in water, climbing or being stuck in a block does.
	 */
	public void resetFallDistance() {
		fallDistance = 0.0;
	}
}
