package me.whereareiam.anvil.agent.client;

import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Stable borrowed connection whose transport is replaced when its process restarts.
 */
public final class ProcessAgentClient implements AgentClient {
	private @Nullable AgentClient connection;

	/**
	 * Attaches the transport for a process execution after the previous execution has closed.
	 *
	 * @param replacement connection for the new process execution
	 * @throws IllegalStateException when the previous connection is still attached
	 */
	public synchronized void attach(@NotNull AgentClient replacement) {
		if (connection != null) {
			try (replacement) {
				throw new IllegalStateException("Close the current agent connection before attaching another");
			}
		}

		connection = replacement;
	}

	@Override
	public synchronized boolean available() {
		return connection != null && connection.available();
	}

	@Override
	public synchronized <Q, R> @Nullable R request(@NotNull AgentOperation<Q, R> operation, @Nullable Q request) {
		return connection().request(operation, request);
	}

	@Override
	public synchronized void close() {
		AgentClient current = connection;
		connection = null;
		if (current != null) current.close();
	}

	synchronized void closeConnection(@NotNull AgentClient expected) {
		if (connection == expected) close();
	}

	private @NotNull AgentClient connection() {
		if (connection == null) throw new AgentUnavailableException("No open connection to the process agent");

		return connection;
	}
}
