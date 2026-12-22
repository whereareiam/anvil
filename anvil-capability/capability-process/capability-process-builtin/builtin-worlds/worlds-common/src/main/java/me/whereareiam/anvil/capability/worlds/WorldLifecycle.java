package me.whereareiam.anvil.capability.worlds;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.api.exception.ChannelUnavailableException;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import me.whereareiam.anvil.capability.worlds.agent.WorldsOperations;
import me.whereareiam.anvil.capability.worlds.agent.model.AgentWorldCreation;
import me.whereareiam.anvil.capability.worlds.agent.model.AgentWorldLoad;
import me.whereareiam.anvil.capability.worlds.agent.model.AgentWorldOutcome;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldGenerator;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldKind;
import me.whereareiam.anvil.capability.worlds.model.ServerWorld;
import me.whereareiam.anvil.capability.worlds.model.WorldCreation;
import me.whereareiam.anvil.capability.worlds.type.WorldGenerator;
import me.whereareiam.anvil.capability.worlds.type.WorldKind;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Creates, loads, unloads and deletes one server's worlds, and deletes the worlds a scenario created when it passes.
 * The server refuses to delete a world a player is still in, and the scenario's players have only just left when it
 * finishes, so a refused deletion of a created world is asked again for a while before it fails.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class WorldLifecycle {
	private static final Duration RETRY_INTERVAL = Duration.ofMillis(25);
	private static final ChannelOperation<AgentWorldCreation, AgentWorldOutcome> CREATE =
			LoadedWorlds.operation(WorldsOperations.CREATE);
	private static final ChannelOperation<AgentWorldLoad, AgentWorldOutcome> LOAD = LoadedWorlds.operation(WorldsOperations.LOAD);
	private static final ChannelOperation<String, AgentWorldOutcome> UNLOAD = LoadedWorlds.operation(WorldsOperations.UNLOAD);
	private static final ChannelOperation<String, AgentWorldOutcome> DELETE = LoadedWorlds.operation(WorldsOperations.DELETE);

	private final @NotNull String process;
	private final @NotNull RequestChannel channel;
	private final @NotNull LoadedWorlds loaded;
	private final @NotNull Duration cleanupTimeout;
	/**
	 * Keys of the worlds the current scenario created and has not deleted or unloaded itself.
	 */
	private final Set<String> created = new LinkedHashSet<>();

	@NotNull ServerWorld create(@NotNull WorldCreation creation) {
		String key = LoadedWorlds.key(creation.key());
		absent(key, creation.kind());

		AgentWorldOutcome outcome = Objects.requireNonNull(channel.request(CREATE, AgentWorldCreation.builder()
				.key(key)
				.kind(agentKind(creation.kind()))
				.seed(creation.seed())
				.generator(agentGenerator(creation.generator()))
				.build()));
		done(outcome, "create the world '" + key + "'");
		synchronized (created) {
			created.add(key);
		}

		return LoadedWorlds.world(Objects.requireNonNull(outcome.world()));
	}

	@NotNull ServerWorld load(@NotNull String world, @NotNull WorldKind kind) {
		String key = LoadedWorlds.key(world);
		absent(key, kind);

		AgentWorldOutcome outcome = Objects.requireNonNull(channel.request(LOAD, AgentWorldLoad.builder()
				.key(key)
				.kind(agentKind(kind))
				.build()));
		done(outcome, "load the world '" + key + "'");

		return LoadedWorlds.world(Objects.requireNonNull(outcome.world()));
	}

	void unload(@NotNull String world) {
		String key = LoadedWorlds.key(world);
		loaded.loaded(key);

		done(Objects.requireNonNull(channel.request(UNLOAD, key)), "unload the world '" + key + "'");
		forget(key);
	}

	void delete(@NotNull String world) {
		String key = LoadedWorlds.key(world);
		loaded.loaded(key);

		done(Objects.requireNonNull(channel.request(DELETE, key)), "delete the world '" + key + "'");
		forget(key);
	}

	/**
	 * Deletes the worlds the finished scenario created and the server still has loaded, when the scenario passed, and
	 * forgets them either way. A server that has stopped has nothing left to delete.
	 *
	 * @param passed whether the scenario passed
	 * @throws IllegalStateException when the server kept refusing to delete a world, with later failures suppressed
	 */
	void finishScenario(boolean passed) {
		List<String> keys;
		synchronized (created) {
			keys = List.copyOf(created);
			created.clear();
		}
		if (!passed || keys.isEmpty()) return;

		try {
			Set<String> worlds = loaded.worlds().stream().map(ServerWorld::key).collect(Collectors.toSet());
			Throwable failure = null;
			for (String key : keys)
				if (worlds.contains(key)) failure = CleanupFailures.attempt(() -> deleteCreated(key), failure);
			CleanupFailures.rethrow(failure);
		} catch (ChannelUnavailableException stopped) {
			// The server stopped, and its worlds went with it.
		}
	}

	/**
	 * Deletes a world the scenario created, asking again while the server refuses, as it does while the players who
	 * have just left are still in it.
	 */
	private void deleteCreated(@NotNull String key) {
		long deadline = System.nanoTime() + cleanupTimeout.toNanos();
		while (true) {
			AgentWorldOutcome outcome = Objects.requireNonNull(channel.request(DELETE, key));
			if (outcome.refusal() == null || System.nanoTime() >= deadline) {
				done(outcome, "delete the world '" + key + "' its scenario created");
				return;
			}

			pauseBeforeRetry();
		}
	}

	private void forget(@NotNull String key) {
		synchronized (created) {
			created.remove(key);
		}
	}

	/**
	 * Checks that a world to create or load is of a kind a server makes and is not loaded yet.
	 */
	private void absent(@NotNull String key, @NotNull WorldKind kind) {
		if (kind == WorldKind.CUSTOM)
			throw new IllegalArgumentException("A server creates and loads OVERWORLD, NETHER or END worlds, not CUSTOM ones");
		if (loaded.world(key).isPresent())
			throw new IllegalArgumentException("'" + process + "' has already loaded the world '" + key + "'");
	}

	/**
	 * Fails with what kept the server from doing a request: a world it does not have or already has, a request the
	 * platform cannot do, or one the server refused.
	 */
	private void done(@NotNull AgentWorldOutcome outcome, @NotNull String request) {
		if (outcome.missing() != null) throw new IllegalArgumentException("'" + process + "' cannot " + request + ": " + outcome.missing());
		if (outcome.unsupported() != null)
			throw new UnsupportedOperationException("'" + process + "' cannot " + request + ": " + outcome.unsupported());
		if (outcome.refusal() != null)
			throw new IllegalStateException("'" + process + "' refused to " + request + ": " + outcome.refusal());
	}

	private void pauseBeforeRetry() {
		try {
			Thread.sleep(RETRY_INTERVAL.toMillis());
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while deleting the worlds of '" + process + "'", exception);
		}
	}

	private static @NotNull AgentWorldKind agentKind(@NotNull WorldKind kind) {
		return switch (kind) {
			case OVERWORLD -> AgentWorldKind.OVERWORLD;
			case NETHER -> AgentWorldKind.NETHER;
			case END -> AgentWorldKind.END;
			case CUSTOM -> AgentWorldKind.CUSTOM;
		};
	}

	private static @NotNull AgentWorldGenerator agentGenerator(@NotNull WorldGenerator generator) {
		return switch (generator) {
			case DEFAULT -> AgentWorldGenerator.DEFAULT;
			case FLAT -> AgentWorldGenerator.FLAT;
			case EMPTY -> AgentWorldGenerator.EMPTY;
		};
	}
}
