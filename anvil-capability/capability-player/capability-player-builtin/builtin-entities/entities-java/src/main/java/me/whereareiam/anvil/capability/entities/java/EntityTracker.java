package me.whereareiam.anvil.capability.entities.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.entities.model.EntityChange;
import me.whereareiam.anvil.capability.entities.model.EntityItem;
import me.whereareiam.anvil.capability.entities.model.SeenEntity;
import me.whereareiam.anvil.capability.entities.type.EntityChangeKind;
import me.whereareiam.anvil.edition.java.protocol.model.entity.CustomName;
import me.whereareiam.anvil.edition.java.protocol.model.entity.CustomNameVisible;
import me.whereareiam.anvil.edition.java.protocol.model.entity.DisplayText;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityDataValue;
import me.whereareiam.anvil.edition.java.protocol.model.entity.SharedFlags;
import me.whereareiam.anvil.edition.java.protocol.model.entity.ShownItem;
import me.whereareiam.anvil.edition.java.protocol.model.inventory.ItemStack;
import me.whereareiam.anvil.edition.java.protocol.model.world.Vec3d;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.type.entity.Relative;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The entities one connection of a player knows, built from the packets of the connection as a client builds them.
 * It separates the facts about an entity from its continuous state: a packet that spawns or removes an entity, or
 * changes what it shows or what it rides, returns the changes it caused, in order, while moves and turns of an entity
 * or the player only update the state that {@link #known()} reads. A spawn over a known ID first removes the old
 * entity, and a change of passengers also changes every entity whose riding of the player it changes.
 *
 * <p>Entities are kept without what depends on the player; their riding of the player and their distance to it are
 * measured whenever a change or {@link #known()} returns them, against the player's position at that moment.</p>
 *
 * <p>Received packets arrive on the connection's thread, the player's own moves on the thread that sends them and
 * reads on the worker's, so every access holds the monitor.</p>
 */
@RequiredArgsConstructor
final class EntityTracker {
	private final int connection;
	private final TrackedPlayer player = new TrackedPlayer();
	private Map<Integer, SeenEntity> entities = new LinkedHashMap<>();

	/**
	 * The server let the player into a level with an entity ID of its own; the client forgets every entity it knew.
	 *
	 * @param entityId the player's own entity ID, which passengers of the player name as their vehicle
	 * @return the disappearance of every known entity
	 */
	synchronized @NotNull List<EntityChange> join(int entityId) {
		List<EntityChange> changes = clear();
		player.join(entityId);
		return changes;
	}

	/**
	 * The client forgets every entity it knew: the player respawned or changed world, the server started configuring
	 * the connection again, or the connection ended.
	 *
	 * @return the disappearance of every known entity
	 */
	synchronized @NotNull List<EntityChange> clear() {
		List<EntityChange> changes = new ArrayList<>();
		for (SeenEntity entity : entities.values())
			changes.add(new EntityChange(EntityChangeKind.DISAPPEARED, measure(entity, entities), null));

		entities = new LinkedHashMap<>();

		return changes;
	}

	/**
	 * Moves the player: the server placed it, or the player sent its own movement. Each coordinate is either absolute
	 * or, when the relatives name its axis, added to the current one.
	 */
	synchronized void movePlayer(@NotNull Vec3d position, @NotNull Set<Relative> relatives) {
		player.move(position, relatives);
	}

	/**
	 * The server spawned an entity.
	 *
	 * @param spawn the packet that spawned it
	 * @return the disappearance of an entity known under the same ID, then the appearance
	 */
	synchronized @NotNull List<EntityChange> spawn(@NotNull ClientboundAddEntity spawn) {
		int entityId = spawn.entityId().value();
		List<EntityChange> changes = new ArrayList<>(remove(List.of(entityId)));
		SeenEntity entity = SeenEntity.builder()
				.connection(connection)
				.id(entityId)
				.uniqueId(spawn.uniqueId())
				.type(spawn.type())
				.x(spawn.position().x())
				.y(spawn.position().y())
				.z(spawn.position().z())
				.yaw(spawn.yaw())
				.pitch(spawn.pitch())
				.build();
		entities.put(entityId, entity);
		changes.add(new EntityChange(EntityChangeKind.APPEARED, measure(entity, entities), null));

		return changes;
	}

	/**
	 * Moves a known entity. Each coordinate is either absolute or, when the relatives name its axis, added to the
	 * current one.
	 */
	synchronized void move(int entityId, @NotNull Vec3d position, @NotNull Set<Relative> relatives) {
		entities.computeIfPresent(entityId, (id, entity) -> entity.toBuilder()
				.x(relatives.contains(Relative.X) ? entity.x() + position.x() : position.x())
				.y(relatives.contains(Relative.Y) ? entity.y() + position.y() : position.y())
				.z(relatives.contains(Relative.Z) ? entity.z() + position.z() : position.z())
				.build());
	}

	/**
	 * Turns a known entity. Each angle, in degrees, is either absolute or added to the current one.
	 */
	synchronized void turn(int entityId, float yaw, float pitch, boolean relativeYaw, boolean relativePitch) {
		entities.computeIfPresent(entityId, (id, entity) -> entity.toBuilder()
				.yaw(relativeYaw ? entity.yaw() + yaw : yaw)
				.pitch(relativePitch ? entity.pitch() + pitch : pitch)
				.build());
	}

	/**
	 * The server changed data of an entity.
	 *
	 * @param entityId the entity's ID
	 * @param values the changed values the protocol models
	 * @return the change, or none for an unknown entity or values that change no fact
	 */
	synchronized @NotNull List<EntityChange> change(int entityId, @NotNull List<EntityDataValue> values) {
		SeenEntity entity = entities.get(entityId);
		if (entity == null) return List.of();

		SeenEntity.SeenEntityBuilder builder = entity.toBuilder();
		for (EntityDataValue value : values) {
			switch (value) {
				case SharedFlags flags -> builder
						.onFire(flags.onFire())
						.sneaking(flags.sneaking())
						.sprinting(flags.sprinting())
						.swimming(flags.swimming())
						.invisible(flags.invisible())
						.glowing(flags.glowing())
						.gliding(flags.gliding());
				case CustomName name -> builder.customName(name.name());
				case CustomNameVisible visible -> builder.customNameVisible(visible.visible());
				case DisplayText text -> builder.text(text.text());
				case ShownItem item -> builder.item(item(item.item()));
			}
		}
		Map<Integer, SeenEntity> next = new LinkedHashMap<>(entities);
		next.put(entityId, builder.build());

		return replace(next);
	}

	/**
	 * Replaces the passengers of a vehicle, which may be the player or an entity the connection does not know.
	 *
	 * @param vehicleId the vehicle's ID
	 * @param passengerIds the IDs of every entity riding it now
	 * @return the change of every entity that mounted, dismounted or carries other passengers now
	 */
	synchronized @NotNull List<EntityChange> mount(int vehicleId, @NotNull List<Integer> passengerIds) {
		Set<Integer> passengers = new HashSet<>(passengerIds);
		Map<Integer, SeenEntity> next = new LinkedHashMap<>(entities);
		next.replaceAll((id, entity) -> {
			boolean rides = passengers.contains(id);
			boolean rode = entity.vehicleId() != null && entity.vehicleId() == vehicleId;
			SeenEntity.SeenEntityBuilder builder = entity.toBuilder();

			if (rides) builder.vehicleId(vehicleId);
			if (rode && !rides) builder.vehicleId(null);
			if (id == vehicleId) builder.clearPassengerIds().passengerIds(passengerIds);

			return builder.build();
		});

		return replace(next);
	}

	/**
	 * Removes entities and dismounts their passengers.
	 *
	 * @param entityIds the IDs of the removed entities
	 * @return the disappearance of every known removed entity, then the change of every passenger or vehicle of one
	 */
	synchronized @NotNull List<EntityChange> remove(@NotNull List<Integer> entityIds) {
		Set<Integer> removed = new HashSet<>(entityIds);
		List<EntityChange> changes = new ArrayList<>();
		for (SeenEntity entity : entities.values()) {
			if (!removed.contains(entity.id())) continue;

			changes.add(new EntityChange(EntityChangeKind.DISAPPEARED, measure(entity, entities), null));
		}
		if (changes.isEmpty()) return changes;

		Map<Integer, SeenEntity> next = new LinkedHashMap<>(entities);
		next.keySet().removeAll(removed);
		next.replaceAll((id, entity) -> {
			SeenEntity.SeenEntityBuilder builder = entity.toBuilder();
			if (entity.vehicleId() != null && removed.contains(entity.vehicleId())) builder.vehicleId(null);
			List<Integer> passengers = entity.passengerIds();
			if (passengers.stream().anyMatch(removed::contains))
				builder.clearPassengerIds().passengerIds(passengers.stream().filter(passenger -> !removed.contains(passenger)).toList());
			return builder.build();
		});
		changes.addAll(replace(next));

		return changes;
	}

	/**
	 * Returns every entity the connection knows now, in the order they appeared, measured against the player's
	 * current position.
	 *
	 * @return the known entities
	 */
	synchronized @NotNull List<SeenEntity> known() {
		return entities.values().stream().map(entity -> measure(entity, entities)).toList();
	}

	/**
	 * Takes the next state of the remaining entities and records a change for each whose facts differ: what it shows,
	 * what it rides, what rides it, and whether it rides the player. A difference only in position or rotation, which
	 * the entity's moves already updated, is no change.
	 */
	private List<EntityChange> replace(Map<Integer, SeenEntity> next) {
		Map<Integer, SeenEntity> previous = entities;
		entities = next;
		List<EntityChange> changes = new ArrayList<>();
		for (SeenEntity entity : next.values()) {
			SeenEntity before = previous.get(entity.id());
			if (before == null || facts(before, previous).equals(facts(entity, next))) continue;

			changes.add(new EntityChange(EntityChangeKind.CHANGED, measure(entity, next), measure(before, previous)));
		}

		return changes;
	}

	private SeenEntity facts(SeenEntity entity, Map<Integer, SeenEntity> known) {
		return entity.toBuilder().ridingPlayer(player.ridden(entity, known)).build();
	}

	private SeenEntity measure(SeenEntity entity, Map<Integer, SeenEntity> known) {
		return entity.toBuilder()
				.ridingPlayer(player.ridden(entity, known))
				.playerDistance(player.distance(entity))
				.build();
	}

	/**
	 * An empty stack shows no item, as the client draws none.
	 */
	private static @Nullable EntityItem item(@Nullable ItemStack stack) {
		if (stack == null || stack.count() <= 0) return null;

		return new EntityItem(stack.id(), stack.count());
	}
}
