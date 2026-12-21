package me.whereareiam.anvil.capability.entities.java;

import me.whereareiam.anvil.capability.entities.model.SeenEntity;
import me.whereareiam.anvil.edition.java.protocol.model.world.Vec3d;
import me.whereareiam.anvil.edition.java.protocol.type.entity.Relative;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The player of one connection as its entities are measured against it: the entity ID the server gave it, which
 * passengers of the player name as their vehicle, and where it is once the server placed it. Its {@link EntityTracker}
 * holds it under its own monitor.
 */
final class TrackedPlayer {
	private static final int NO_PLAYER = -1;

	private int id = NO_PLAYER;
	private double x;
	private double y;
	private double z;
	private boolean placed;

	/**
	 * The server let the player into a level with an entity ID of its own.
	 */
	void join(int entityId) {
		id = entityId;
	}

	/**
	 * Moves the player: the server placed it, or the player sent its own movement. Each coordinate is either absolute
	 * or, when the relatives name its axis, added to the current one.
	 */
	void move(@NotNull Vec3d position, @NotNull Set<Relative> relatives) {
		x = relatives.contains(Relative.X) ? x + position.x() : position.x();
		y = relatives.contains(Relative.Y) ? y + position.y() : position.y();
		z = relatives.contains(Relative.Z) ? z + position.z() : position.z();
		placed = true;
	}

	/**
	 * Follows the entity's vehicles down to the one that rides nothing, stopping at an unknown vehicle or a loop.
	 *
	 * @return whether the entity rides the player, directly or through other vehicles
	 */
	boolean ridden(@NotNull SeenEntity entity, @NotNull Map<Integer, SeenEntity> known) {
		if (id == NO_PLAYER) return false;

		Set<Integer> visited = new HashSet<>();
		Integer vehicleId = entity.vehicleId();
		while (vehicleId != null && visited.add(vehicleId)) {
			if (vehicleId == id) return true;

			SeenEntity vehicle = known.get(vehicleId);
			vehicleId = vehicle == null ? null : vehicle.vehicleId();
		}

		return false;
	}

	/**
	 * Returns the entity's distance to the player, or null before the server placed the player.
	 */
	@Nullable Double distance(@NotNull SeenEntity entity) {
		if (!placed) return null;

		double dx = entity.x() - x;
		double dy = entity.y() - y;
		double dz = entity.z() - z;

		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
