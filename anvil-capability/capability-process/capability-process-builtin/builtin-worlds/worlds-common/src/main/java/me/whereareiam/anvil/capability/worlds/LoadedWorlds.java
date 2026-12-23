package me.whereareiam.anvil.capability.worlds;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import me.whereareiam.anvil.capability.worlds.agent.WorldsOperations;
import me.whereareiam.anvil.capability.worlds.agent.model.AgentWorld;
import me.whereareiam.anvil.capability.worlds.agent.model.AgentWorldList;
import me.whereareiam.anvil.capability.worlds.agent.placement.model.AgentLocation;
import me.whereareiam.anvil.capability.worlds.agent.placement.model.AgentPlacement;
import me.whereareiam.anvil.capability.worlds.agent.placement.model.AgentPlacements;
import me.whereareiam.anvil.capability.worlds.agent.placement.model.AgentTransfer;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldKind;
import me.whereareiam.anvil.capability.worlds.model.ServerWorld;
import me.whereareiam.anvil.capability.worlds.model.WorldLocation;
import me.whereareiam.anvil.capability.worlds.type.WorldKind;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The worlds one server has loaded and the players in them: reads them from the server's worlds agent extension and
 * moves a player between them. It also owns how the agent's worlds become the capability's, which the other parts of
 * the worlds capability share.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class LoadedWorlds {
	private static final ChannelOperation<Void, AgentWorldList> WORLDS = operation(WorldsOperations.WORLDS);
	private static final ChannelOperation<Void, AgentPlacements> PLACEMENTS = operation(WorldsOperations.PLACEMENTS);
	private static final ChannelOperation<AgentTransfer, Boolean> SEND = operation(WorldsOperations.SEND);

	private final @NotNull String process;
	private final @NotNull RequestChannel channel;

	@NotNull List<ServerWorld> worlds() {
		return Objects.requireNonNull(channel.request(WORLDS, null)).worlds().stream()
				.map(LoadedWorlds::world)
				.toList();
	}

	@NotNull Optional<ServerWorld> world(@NotNull String key) {
		String world = key(key);

		return worlds().stream().filter(loaded -> loaded.key().equals(world)).findFirst();
	}

	/**
	 * Returns a world the server has loaded, failing with the worlds it has when it has not loaded this one.
	 */
	@NotNull ServerWorld loaded(@NotNull String key) {
		List<ServerWorld> worlds = worlds();

		return worlds.stream()
				.filter(world -> world.key().equals(key))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("'" + process + "' has not loaded the world '" + key
						+ "'; it has " + worlds.stream().map(ServerWorld::key).toList()));
	}

	@NotNull Optional<WorldLocation> location(@NotNull SimulatedPlayer player) {
		return placement(player).map(placement -> location(placement.location()));
	}

	void send(@NotNull SimulatedPlayer player, @NotNull String world) {
		send(player, loaded(key(world)).spawn());
	}

	void send(@NotNull SimulatedPlayer player, @NotNull WorldLocation location) {
		WorldLocation target = location.toBuilder().world(key(location.world())).build();
		loaded(target.world());
		AgentPlacement placement = placement(player)
				.orElseThrow(() -> new IllegalStateException("Player '" + player.name() + "' is not on '" + process + "'"));

		AgentTransfer transfer = AgentTransfer.builder()
				.uniqueId(placement.uniqueId())
				.location(AgentLocation.builder()
						.world(target.world())
						.x(target.x())
						.y(target.y())
						.z(target.z())
						.yaw(target.yaw())
						.pitch(target.pitch())
						.build())
				.build();
		if (!Boolean.TRUE.equals(channel.request(SEND, transfer)))
			throw new IllegalStateException("'" + process + "' refused to move player '" + player.name() + "' to '"
					+ target.world() + "'");
	}

	private @NotNull Optional<AgentPlacement> placement(@NotNull SimulatedPlayer player) {
		Set<UUID> uniqueIds = uniqueIds(player);

		return Objects.requireNonNull(channel.request(PLACEMENTS, null)).placements().stream()
				.filter(placement -> uniqueIds.contains(placement.uniqueId()))
				.findFirst();
	}

	/**
	 * Names a world by its level's key, putting a key without a namespace in the {@code minecraft} namespace.
	 */
	static @NotNull String key(@NotNull String world) {
		return world.indexOf(':') < 0 ? "minecraft:" + world : world;
	}

	static @NotNull ServerWorld world(@NotNull AgentWorld world) {
		return ServerWorld.builder()
				.key(world.key())
				.kind(kind(world.kind()))
				.spawn(location(world.spawn()))
				.build();
	}

	/**
	 * Returns the UUIDs of every profile a player's client was granted, read on every call, so a profile granted at a
	 * later login counts as well.
	 */
	static @NotNull Set<UUID> uniqueIds(@NotNull SimulatedPlayer player) {
		return player.grantedProfiles().stream()
				.map(PlayerProfile::uniqueId)
				.collect(Collectors.toSet());
	}

	/**
	 * Names an operation of the worlds agent extension on the process's request channel.
	 */
	static <Q, R> @NotNull ChannelOperation<Q, R> operation(@NotNull AgentOperation<Q, R> operation) {
		return new ChannelOperation<>(operation.name(), operation.requestType(), operation.responseType(),
				operation.timeout());
	}

	private static @NotNull WorldLocation location(@NotNull AgentLocation location) {
		return WorldLocation.builder()
				.world(location.world())
				.x(location.x())
				.y(location.y())
				.z(location.z())
				.yaw(location.yaw())
				.pitch(location.pitch())
				.build();
	}

	private static @NotNull WorldKind kind(@NotNull AgentWorldKind kind) {
		return switch (kind) {
			case OVERWORLD -> WorldKind.OVERWORLD;
			case NETHER -> WorldKind.NETHER;
			case END -> WorldKind.END;
			case CUSTOM -> WorldKind.CUSTOM;
		};
	}
}
