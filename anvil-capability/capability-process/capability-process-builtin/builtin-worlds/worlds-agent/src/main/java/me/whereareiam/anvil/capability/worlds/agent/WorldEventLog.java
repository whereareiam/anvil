package me.whereareiam.anvil.capability.worlds.agent;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentLogRequest;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldEvent;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldEvents;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldEventType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * The worlds one server process loaded and unloaded while it ran, in order, under an identity of their own, so a host
 * reading them tells a restarted process's log from the one it read before. A platform side records each event as its
 * platform reports it; the host reads what it has not read yet.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class WorldEventLog {
	@NotNull
	private final String identity;
	@NotNull
	private final LongSupplier clock;
	private final List<AgentWorldEvent> events = new ArrayList<>();

	/**
	 * Starts an empty log with a new identity, timed on the system clock.
	 */
	public WorldEventLog() {
		this(UUID.randomUUID().toString(), System::currentTimeMillis);
	}

	/**
	 * Records the server loading a world.
	 *
	 * @param world the key of the world's level
	 */
	public void loaded(@NotNull String world) {
		record(world, AgentWorldEventType.LOADED);
	}

	/**
	 * Records the server unloading a world.
	 *
	 * @param world the key of the world's level
	 */
	public void unloaded(@NotNull String world) {
		record(world, AgentWorldEventType.UNLOADED);
	}

	/**
	 * Returns the events a host has not read yet: those after the requested position of this log, or every event when
	 * the host last read another log.
	 *
	 * @param request what the host read last
	 * @return this log's identity and the events after the request
	 */
	public synchronized @NotNull AgentWorldEvents since(@NotNull AgentLogRequest request) {
		long after = Objects.equals(request.log(), identity) ? request.after() : 0;
		int from = (int) Math.min(Math.max(after, 0), events.size());

		return AgentWorldEvents.builder()
				.log(identity)
				.events(new ArrayList<>(events.subList(from, events.size())))
				.build();
	}

	private synchronized void record(@NotNull String world, @NotNull AgentWorldEventType type) {
		events.add(AgentWorldEvent.builder()
				.position(events.size() + 1L)
				.world(world)
				.type(type)
				.at(clock.getAsLong())
				.build());
	}
}
