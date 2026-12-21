package me.whereareiam.anvil.edition.java.physics.entity.placement;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.edition.java.physics.geometry.Box;
import me.whereareiam.anvil.edition.java.physics.geometry.Vector;
import org.jetbrains.annotations.NotNull;

/**
 * Where an entity is and how it faces, as vanilla's {@code Entity} keeps it: its position, the position at the start of
 * the tick, its bounding box and the dimensions that size it, and its view. The box follows the position and the
 * dimensions, as {@code Entity.setPos} and {@code Entity.refreshDimensions} rebuild it.
 *
 * <p>Not thread-safe; its owner serializes ticks and placements.</p>
 */
@Getter
@Setter
public final class EntityPlacement {
	@Setter(AccessLevel.NONE)
	private @NotNull Vector position = Vector.ZERO;
	/**
	 * The position at the start of the tick ({@code xo}, {@code yo}, {@code zo}).
	 */
	private @NotNull Vector oldPosition = Vector.ZERO;
	@Setter(AccessLevel.NONE)
	private @NotNull Box box;
	@Setter(AccessLevel.NONE)
	private @NotNull EntityDimensions dimensions;
	private float yaw;
	private float pitch;

	/**
	 * Creates the placement of an entity at the world's origin.
	 *
	 * @param dimensions the entity's size
	 */
	public EntityPlacement(@NotNull EntityDimensions dimensions) {
		this.dimensions = dimensions;
		this.box = Box.at(position, dimensions.width(), dimensions.height());
	}

	/**
	 * Places the entity's feet and rebuilds its box there ({@code Entity.setPos}).
	 *
	 * @param position the new position
	 */
	public void position(@NotNull Vector position) {
		this.position = position;
		this.box = Box.at(position, dimensions.width(), dimensions.height());
	}

	/**
	 * Moves the box and reads the position back from it, as before 1.17 ({@code setLocationFromBoundingbox}).
	 *
	 * @param movement the movement
	 */
	public void moveBox(@NotNull Vector movement) {
		box = box.move(movement);
		position = new Vector((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
	}

	/**
	 * Changes the entity's dimensions and rebuilds its box ({@code Entity.refreshDimensions}).
	 *
	 * @param dimensions the new dimensions
	 */
	public void dimensions(@NotNull EntityDimensions dimensions) {
		this.dimensions = dimensions;
		box = Box.at(position, dimensions.width(), dimensions.height());
	}
}
