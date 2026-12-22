package me.whereareiam.anvil.capability.worlds;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import me.whereareiam.anvil.capability.worlds.agent.WorldsOperations;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentLogRequest;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldEvent;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldEvents;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldEventType;
import me.whereareiam.anvil.capability.worlds.model.WorldEvent;
import me.whereareiam.anvil.capability.worlds.type.WorldEventType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The worlds one server reported loading and unloading, read from its worlds agent extension as they are needed and
 * kept, so a restarted server's earlier events stay, followed by those of its new process.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class WorldEventHistory {
	private static final ChannelOperation<AgentLogRequest, AgentWorldEvents> EVENTS =
			LoadedWorlds.operation(WorldsOperations.EVENTS);

	private final @NotNull RequestChannel channel;
	private final List<WorldEvent> events = new ArrayList<>();
	private @Nullable String log;
	private long read;

	/**
	 * Reads the world events the agent reported since the last read, and returns every event kept so far. A log the
	 * agent no longer keeps, because the server restarted, is followed by the new process's log from its start.
	 */
	synchronized @NotNull List<WorldEvent> events() {
		AgentWorldEvents unread = Objects.requireNonNull(channel.request(EVENTS, AgentLogRequest.builder()
				.log(log)
				.after(read)
				.build()));
		if (!unread.log().equals(log)) read = 0;
		log = unread.log();
		for (AgentWorldEvent event : unread.events()) {
			events.add(new WorldEvent(event.world(), type(event.type()), Instant.ofEpochMilli(event.at())));
			read = event.position();
		}

		return List.copyOf(events);
	}

	private static @NotNull WorldEventType type(@NotNull AgentWorldEventType type) {
		return switch (type) {
			case LOADED -> WorldEventType.LOADED;
			case UNLOADED -> WorldEventType.UNLOADED;
		};
	}
}
