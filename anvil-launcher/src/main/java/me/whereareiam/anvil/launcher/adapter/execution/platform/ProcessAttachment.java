package me.whereareiam.anvil.launcher.adapter.execution.platform;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.client.ProcessAgentClient;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnectionProvider;
import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What one prepared platform process's generations attach to: its agent client, which each generation's launch
 * connects once it started, the action run once a generation is ready, and the owner of its capabilities.
 */
@RequiredArgsConstructor
final class ProcessAttachment {
	private final @NotNull ProcessTarget target;
	private final @NotNull AgentConnectionProvider connections;
	private final @Nullable ProcessAgentClient agent;
	private final @Nullable Runnable ready;
	/**
	 * The owner of the process's capabilities, or null when it has none.
	 */
	@Getter
	private final @Nullable CapabilityOwner<ProcessCapability> owner;

	/**
	 * Creates the launch of one generation that runs a command.
	 *
	 * @param command the generation's Java command
	 * @return the generation's launch, connecting its agent once it started
	 */
	@NotNull PreparedLaunch launch(@NotNull JavaCommand command) {
		return new ProcessLaunch(command, target, connections, agent, ready);
	}
}
