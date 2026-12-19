package me.whereareiam.anvil.agent.client.transport.connection;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * JSON-backed implementation of the typed platform-agent contract.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class JsonAgentClient implements AgentClient {
	private final @NotNull AgentConnection connection;

	@Override
	public boolean available() {
		return connection.available();
	}

	@Override
	public <Q, R> @Nullable R request(@NotNull AgentOperation<Q, R> operation, @Nullable Q request) {
		return connection.request(operation, request);
	}

	@Override
	public void close() {
		connection.close();
	}
}
