package me.whereareiam.anvil.agent.velocity;

import me.whereareiam.anvil.agent.api.model.AgentProfile;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.event.PlayerEvents;
import me.whereareiam.anvil.agent.server.api.transport.AgentServer;
import me.whereareiam.anvil.agent.server.api.transport.AgentServerProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The agent server a test's agent starts: it records the player events the agent reports, by agent, instead of
 * serving them to a host.
 */
public final class RecordingAgentServers implements AgentServerProvider {
	private static final Map<PlatformAgent, List<String>> REPORTED = new ConcurrentHashMap<>();
	private static final Map<PlatformAgent, Boolean> CLOSED = new ConcurrentHashMap<>();

	static @NotNull List<String> reported(@NotNull PlatformAgent agent) {
		return List.copyOf(REPORTED.getOrDefault(agent, List.of()));
	}

	static boolean closed(@NotNull PlatformAgent agent) {
		return CLOSED.getOrDefault(agent, false);
	}

	@Override
	public @NotNull AgentServer start(@NotNull PlatformAgent agent, @NotNull Consumer<String> logger) {
		List<String> reported = REPORTED.computeIfAbsent(agent, ignored -> new CopyOnWriteArrayList<>());
		PlayerEvents events = new PlayerEvents() {
			@Override
			public void joined(@NotNull AgentProfile profile, @Nullable String server) {
				reported.add("joined " + profile.username() + " " + server);
			}

			@Override
			public void left(@NotNull AgentProfile profile, @Nullable String server) {
				reported.add("left " + profile.username() + " " + server);
			}
		};

		return new AgentServer() {
			@Override
			public @NotNull PlayerEvents playerEvents() {
				return events;
			}

			@Override
			public void close() {
				CLOSED.put(agent, true);
			}
		};
	}
}
