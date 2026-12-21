package me.whereareiam.anvil.capability.worlds;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.model.player.Expectation;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.capability.api.history.HistoryCursor;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.worlds.model.ServerWorld;
import me.whereareiam.anvil.capability.worlds.model.WorldChange;
import me.whereareiam.anvil.capability.worlds.model.WorldCreation;
import me.whereareiam.anvil.capability.worlds.model.WorldEvent;
import me.whereareiam.anvil.capability.worlds.model.WorldLocation;
import me.whereareiam.anvil.capability.worlds.type.WorldEventType;
import me.whereareiam.anvil.capability.worlds.type.WorldKind;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Worlds capability of one server, over the operations its worlds agent extension answers. It routes each operation
 * to the part that owns it: {@link LoadedWorlds} reads the worlds and moves players, {@link WorldLifecycle} creates,
 * loads, unloads and deletes worlds, and {@link WorldChangeHistory} and {@link WorldEventHistory} keep what the server
 * reported, which its watches wait on.
 *
 * <p>A simulated player is matched by the UUIDs of every profile its client was granted, read on every call, so a
 * profile granted at a later login counts as well.</p>
 *
 * <p>The worlds a scenario created are deleted when it passes, if the server still has them loaded, so a server kept
 * for later scenarios offers each the worlds it started with. After a failed scenario the worlds stay for
 * diagnostics.</p>
 */
final class AgentWorlds implements Worlds {
	private static final Duration CLEANUP_TIMEOUT = Duration.ofSeconds(10);

	private final @NotNull String process;
	private final @NotNull LoadedWorlds loaded;
	private final @NotNull WorldLifecycle lifecycle;
	private final @NotNull WorldChangeHistory changes;
	private final @NotNull WorldEventHistory events;

	AgentWorlds(@NotNull String process, @NotNull RequestChannel channel) {
		this(process, channel, CLEANUP_TIMEOUT);
	}

	AgentWorlds(@NotNull String process, @NotNull RequestChannel channel, @NotNull Duration cleanupTimeout) {
		this.process = process;
		this.loaded = new LoadedWorlds(process, channel);
		this.lifecycle = new WorldLifecycle(process, channel, loaded, cleanupTimeout);
		this.changes = new WorldChangeHistory(channel);
		this.events = new WorldEventHistory(channel);
	}

	@Override
	public @NotNull List<ServerWorld> worlds() {
		return loaded.worlds();
	}

	@Override
	public @NotNull Optional<ServerWorld> world(@NotNull String key) {
		return loaded.world(key);
	}

	@Override
	public @NotNull Optional<WorldLocation> location(@NotNull SimulatedPlayer player) {
		return loaded.location(player);
	}

	@Override
	public void send(@NotNull SimulatedPlayer player, @NotNull String world) {
		loaded.send(player, world);
	}

	@Override
	public void send(@NotNull SimulatedPlayer player, @NotNull WorldLocation location) {
		loaded.send(player, location);
	}

	@Override
	public @NotNull ServerWorld create(@NotNull WorldCreation creation) {
		return lifecycle.create(creation);
	}

	@Override
	public @NotNull ServerWorld load(@NotNull String world, @NotNull WorldKind kind) {
		return lifecycle.load(world, kind);
	}

	@Override
	public void unload(@NotNull String world) {
		lifecycle.unload(world);
	}

	@Override
	public void delete(@NotNull String world) {
		lifecycle.delete(world);
	}

	/**
	 * Deletes the worlds the finished scenario created and the server still has loaded, when the scenario passed, and
	 * forgets them either way.
	 *
	 * @param passed whether the scenario passed
	 * @throws IllegalStateException when the server kept refusing to delete a world, with later failures suppressed
	 */
	void finishScenario(boolean passed) {
		lifecycle.finishScenario(passed);
	}

	@Override
	public @NotNull WorldChangeWatch watch() {
		return new Watch(new HistoryCursor<>(changes::changes));
	}

	@Override
	public @NotNull WorldEventWatch watchWorlds() {
		return new EventWatch(new HistoryCursor<>(events::events));
	}

	/**
	 * A watch over the world changes the server reports.
	 */
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	private final class Watch implements WorldChangeWatch {
		@NotNull
		private final HistoryCursor<WorldChange> cursor;

		@Override
		public @NotNull WorldChange changed(@NotNull SimulatedPlayer player, @NotNull String world, @NotNull Duration timeout) {
			String key = LoadedWorlds.key(world);
			return next(of(player).and(change -> change.to().equals(key)), timeout,
					"'" + process + "' did not move player '" + player.name() + "' to '" + key + "'");
		}

		@Override
		public @NotNull WorldChange changed(@NotNull SimulatedPlayer player, @NotNull Duration timeout) {
			return next(of(player), timeout, "'" + process + "' did not move player '" + player.name() + "' to another world");
		}

		@Override
		public void neverChanged(@NotNull SimulatedPlayer player, @NotNull Duration duration) {
			Predicate<WorldChange> matcher = of(player);
			try {
				cursor.await(matcher, duration, () -> "moved");
			} catch (IllegalStateException quiet) {
				if (cursor.find(matcher) == null) return;
			}

			WorldChange change = Objects.requireNonNull(cursor.find(matcher));
			throw new IllegalStateException("'" + process + "' moved player '" + player.name() + "' from '"
					+ change.from() + "' to '" + change.to() + "', which it must not do");
		}

		@Override
		public @NotNull Expectation expectChanged(@NotNull SimulatedPlayer player, @NotNull String world) {
			String key = LoadedWorlds.key(world);
			Predicate<WorldChange> matcher = of(player).and(change -> change.to().equals(key));

			return Expectation.of("be moved to '" + key + "' by '" + process + "'", () -> cursor.find(matcher) != null);
		}

		@Override
		public @NotNull List<WorldChange> unread() {
			return cursor.unread();
		}

		private @NotNull WorldChange next(@NotNull Predicate<WorldChange> matcher, @NotNull Duration timeout,
				@NotNull String failure) {
			cursor.await(matcher, timeout, () -> failure + " within " + timeout);
			return Objects.requireNonNull(cursor.take(matcher));
		}

		private @NotNull Predicate<WorldChange> of(@NotNull SimulatedPlayer player) {
			return change -> LoadedWorlds.uniqueIds(player).contains(change.profile().uniqueId());
		}
	}

	/**
	 * A watch over the worlds the server loads and unloads.
	 */
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	private final class EventWatch implements WorldEventWatch {
		@NotNull
		private final HistoryCursor<WorldEvent> cursor;

		@Override
		public @NotNull WorldEvent loaded(@NotNull String world, @NotNull Duration timeout) {
			String key = LoadedWorlds.key(world);
			return next(of(key, WorldEventType.LOADED), timeout, "'" + process + "' did not load the world '" + key + "'");
		}

		@Override
		public @NotNull WorldEvent unloaded(@NotNull String world, @NotNull Duration timeout) {
			String key = LoadedWorlds.key(world);
			return next(of(key, WorldEventType.UNLOADED), timeout, "'" + process + "' did not unload the world '" + key + "'");
		}

		@Override
		public void neverLoaded(@NotNull String world, @NotNull Duration duration) {
			String key = LoadedWorlds.key(world);
			Predicate<WorldEvent> matcher = of(key, WorldEventType.LOADED);
			try {
				cursor.await(matcher, duration, () -> "loaded");
			} catch (IllegalStateException quiet) {
				if (cursor.find(matcher) == null) return;
			}

			throw new IllegalStateException("'" + process + "' loaded the world '" + key + "', which it must not do");
		}

		@Override
		public @NotNull Expectation expectLoaded(@NotNull String world) {
			String key = LoadedWorlds.key(world);
			Predicate<WorldEvent> matcher = of(key, WorldEventType.LOADED);

			return Expectation.of("see '" + process + "' load the world '" + key + "'", () -> cursor.find(matcher) != null);
		}

		@Override
		public @NotNull List<WorldEvent> unread() {
			return cursor.unread();
		}

		private @NotNull WorldEvent next(@NotNull Predicate<WorldEvent> matcher, @NotNull Duration timeout,
				@NotNull String failure) {
			cursor.await(matcher, timeout, () -> failure + " within " + timeout);
			return Objects.requireNonNull(cursor.take(matcher));
		}

		private @NotNull Predicate<WorldEvent> of(@NotNull String key, @NotNull WorldEventType type) {
			return event -> event.type() == type && event.world().equals(key);
		}
	}
}
