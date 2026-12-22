package me.whereareiam.anvil.capability.worlds;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import me.whereareiam.anvil.capability.worlds.agent.WorldsOperations;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentLogRequest;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldChange;
import me.whereareiam.anvil.capability.worlds.agent.change.model.AgentWorldChanges;
import me.whereareiam.anvil.capability.worlds.model.WorldChange;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The world changes one server reported, read from its worlds agent extension as they are needed and kept, so a
 * restarted server's earlier changes stay, followed by those of its new process.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class WorldChangeHistory {
	private static final ChannelOperation<AgentLogRequest, AgentWorldChanges> CHANGES =
			LoadedWorlds.operation(WorldsOperations.CHANGES);

	private final @NotNull RequestChannel channel;
	private final List<WorldChange> changes = new ArrayList<>();
	private @Nullable String log;
	private long read;

	/**
	 * Reads the changes the agent reported since the last read, and returns every change kept so far. A log the agent
	 * no longer keeps, because the server restarted, is followed by the new process's log from its start.
	 */
	synchronized @NotNull List<WorldChange> changes() {
		AgentWorldChanges unread = Objects.requireNonNull(channel.request(CHANGES, AgentLogRequest.builder()
				.log(log)
				.after(read)
				.build()));
		if (!unread.log().equals(log)) read = 0;
		log = unread.log();
		for (AgentWorldChange change : unread.changes()) {
			changes.add(new WorldChange(new PlayerProfile(change.username(), change.uniqueId()), change.from(),
					change.to(), Instant.ofEpochMilli(change.at())));
			read = change.position();
		}

		return List.copyOf(changes);
	}
}
