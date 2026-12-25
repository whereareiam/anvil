package me.whereareiam.anvil.launcher.adapter.execution.platform;

import me.whereareiam.anvil.agent.client.AgentSession;
import me.whereareiam.anvil.agent.client.ProcessAgentClient;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnectionProvider;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;

/**
 * Connects execution addresses and generation callbacks to an agent-owned session.
 */
final class ProcessLaunch implements PreparedLaunch {
	private final @NotNull JavaCommand command;
	private final @Nullable AgentSession agent;
	private final @Nullable Runnable ready;

	ProcessLaunch(
			@NotNull JavaCommand command,
			@NotNull ProcessTarget target,
			@NotNull AgentConnectionProvider connections,
			@Nullable ProcessAgentClient client,
			@Nullable Runnable ready
	) {
		this.ready = ready;
		if (client == null) {
			agent = null;
			this.command = command;
			return;
		}

		InetSocketAddress bind = InetSocketAddress.createUnresolved(target.agentBindAddress(), target.agentPort());
		agent = new AgentSession(client, connections, bind, target.agentAddress().getPort());
		this.command = command.toBuilder().environment(agent.environment()).build();
	}

	@Override
	public @NotNull JavaCommand command() {
		return command;
	}

	@Override
	public void started() {
		if (agent != null) agent.connect();
		if (ready != null) ready.run();
	}

	@Override
	public void close() {
		if (agent != null) agent.close();
	}
}
