package me.whereareiam.anvil.launcher.adapter.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.client.api.AgentDirectory;
import me.whereareiam.anvil.capability.api.platform.ProcessPlatform;
import org.jetbrains.annotations.NotNull;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The platforms of one scenario's processes, each read through its agent and shared by every capability of that
 * process. Processes that already ran when the scenario began, such as those kept for the engine's lifetime, report
 * only what happens from then on.
 */
@RequiredArgsConstructor
public final class ScenarioPlatforms {
	/**
	 * Every agent the scenario reaches, its own processes' and the retained ones'.
	 */
	private final @NotNull AgentDirectory agents;
	private final Map<String, AgentProcessPlatform> platforms = new ConcurrentHashMap<>();
	private final Instant began = Instant.now();

	/**
	 * Returns the platform of one process.
	 *
	 * @param process scenario process name
	 * @return the process's platform
	 */
	public @NotNull ProcessPlatform platform(@NotNull String process) {
		return of(process);
	}

	private AgentProcessPlatform of(String process) {
		return platforms.computeIfAbsent(process, name -> new AgentProcessPlatform(name, () -> agents.find(name), began));
	}
}
