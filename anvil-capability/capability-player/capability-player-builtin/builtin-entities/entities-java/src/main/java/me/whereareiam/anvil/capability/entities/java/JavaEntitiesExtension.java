package me.whereareiam.anvil.capability.entities.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.entities.channel.EntitiesChannel;
import me.whereareiam.anvil.capability.entities.model.EntityChange;
import me.whereareiam.anvil.capability.entities.model.KnownEntities;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundRemoveEntities;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundSetPassengers;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundEntityPositionSync;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundMoveEntityPos;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundMoveEntityPosRot;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundMoveEntityRot;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundTeleportEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ClientboundPlayerPosition;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPosRot;
import me.whereareiam.anvil.edition.java.protocol.type.entity.Relative;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * Installs the built-in entities capability for players that speak the Java Edition protocol. Each connection of the
 * player gets its own {@link EntityTracker}, numbered as the player's next connection, which applies the packets the
 * connection receives and the moves the player sends. The extension emits the facts the tracker reports and answers
 * reads of the entities from the tracker of the current connection, so positions, which change with every move, never
 * travel as events. When a connection ends or is replaced, its entities disappear; when the player is destroyed,
 * nothing more is emitted.
 *
 * <p>Releases from Minecraft 1.21.2 on also correct positions through a sync packet, which the extension follows
 * where the player's release carries it.</p>
 */
public final class JavaEntitiesExtension implements WorkerExtension {
	/**
	 * The axes a move by a delta adds to the entity's position.
	 */
	private static final Set<Relative> RELATIVE_POSITION = Set.of(Relative.X, Relative.Y, Relative.Z);

	@Override
	public @NotNull String id() {
		return EntitiesChannel.ID;
	}

	@Override
	public @NotNull WorkerBinding bind(
			@NotNull PlayerBindingContext player,
			@NotNull OperationRegistry operations
	) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		Binding binding = new Binding(player, protocol);
		operations.register(EntitiesChannel.KNOWN, ignored -> binding.known());

		return binding.listen();
	}

	/**
	 * One player's trackers and listeners.
	 */
	@RequiredArgsConstructor
	private static final class Binding {
		private final @NotNull PlayerBindingContext player;
		private final @NotNull JavaProtocol protocol;
		private final AtomicInteger connections = new AtomicInteger();
		private final AtomicReference<EntityTracker> current = new AtomicReference<>();
		private final List<Subscription> listening = new ArrayList<>();

		private KnownEntities known() {
			EntityTracker tracker = current.get();
			return new KnownEntities(tracker == null ? List.of() : tracker.known());
		}

		private WorkerBinding listen() {
			Subscription connections = player.bindConnection(this::connected);
			facts(ClientboundLogin.class, (tracker, login) -> tracker.join(login.entityId().value()));
			facts(ClientboundRespawn.class, (tracker, respawn) -> tracker.clear());
			optionalFacts(ClientboundStartConfiguration.class, (tracker, configuration) -> tracker.clear());
			facts(ClientboundAddEntity.class, EntityTracker::spawn);

			moves();
			facts(ClientboundSetEntityData.class, (tracker, data) ->
					tracker.change(data.entityId().value(), data.values()));
			facts(ClientboundSetPassengers.class, (tracker, passengers) ->
					tracker.mount(passengers.vehicleId().value(), values(passengers.passengerIds())));
			facts(ClientboundRemoveEntities.class, (tracker, removed) ->
					tracker.remove(values(removed.entityIds())));

			Subscription binding = Subscription.all(
					() -> current.set(null),
					Subscription.all(listening),
					connections
			);

			return binding::close;
		}

		/**
		 * Starts the tracker of a new connection, whose entities disappear when the connection ends unless the player
		 * was destroyed first.
		 */
		private Subscription connected() {
			EntityTracker tracker = new EntityTracker(connections.incrementAndGet());
			current.set(tracker);
			return () -> {
				if (current.compareAndSet(tracker, null)) emit(tracker.clear());
			};
		}

		private void moves() {
			state(ClientboundMoveEntityPos.class, (tracker, move) ->
					tracker.move(move.entityId().value(), move.delta(), RELATIVE_POSITION));
			state(ClientboundMoveEntityPosRot.class, (tracker, move) -> {
				tracker.move(move.entityId().value(), move.delta(), RELATIVE_POSITION);
				tracker.turn(move.entityId().value(), move.yaw(), move.pitch(), false, false);
			});
			state(ClientboundMoveEntityRot.class, (tracker, turn) ->
					tracker.turn(turn.entityId().value(), turn.yaw(), turn.pitch(), false, false));
			state(ClientboundTeleportEntity.class, (tracker, teleport) -> {
				Set<Relative> relatives = teleport.relatives();
				tracker.move(teleport.entityId().value(), teleport.position(), relatives);
				tracker.turn(teleport.entityId().value(), teleport.yaw(), teleport.pitch(),
						relatives.contains(Relative.YAW), relatives.contains(Relative.PITCH));
			});
			if (protocol.supports(ClientboundEntityPositionSync.class))
				state(ClientboundEntityPositionSync.class, (tracker, sync) -> {
					tracker.move(sync.entityId().value(), sync.position(), Set.of());
					tracker.turn(sync.entityId().value(), sync.yaw(), sync.pitch(), false, false);
				});

			state(ClientboundPlayerPosition.class, (tracker, placed) -> tracker.movePlayer(placed.position(), placed.relatives()));
			listening.add(protocol.listenSent(ServerboundMovePlayerPosRot.class, move ->
					withTracker(tracker -> tracker.movePlayer(move.position(), Set.of()))));
		}

		/**
		 * Applies the packets of one type that cause facts, which the extension emits.
		 */
		private <P extends ClientboundPacket> void facts(
				Class<P> type,
				BiFunction<EntityTracker, P, List<EntityChange>> apply
		) {
			listening.add(protocol.listen(type, packet ->
					withTracker(tracker -> emit(apply.apply(tracker, packet)))));
		}

		private <P extends ClientboundPacket> void optionalFacts(
				Class<P> type,
				BiFunction<EntityTracker, P, List<EntityChange>> apply
		) {
			if (protocol.supports(type)) facts(type, apply);
		}

		/**
		 * Applies the packets of one type that only update the state reads see.
		 */
		private <P extends ClientboundPacket> void state(Class<P> type, BiConsumer<EntityTracker, P> apply) {
			listening.add(protocol.listen(type, packet -> withTracker(tracker -> apply.accept(tracker, packet))));
		}

		private void withTracker(Consumer<EntityTracker> action) {
			EntityTracker tracker = current.get();
			if (tracker != null) action.accept(tracker);
		}

		private void emit(List<EntityChange> changes) {
			for (EntityChange change : changes) player.emit(EntitiesChannel.CHANGED, change);
		}

		/**
		 * Reads the numbers of entity IDs, which the tracker and the channel carry.
		 */
		private static List<Integer> values(List<EntityId> entityIds) {
			return entityIds.stream().map(EntityId::value).toList();
		}
	}
}
