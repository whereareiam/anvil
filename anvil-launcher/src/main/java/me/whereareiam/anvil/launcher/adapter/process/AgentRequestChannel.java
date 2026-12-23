package me.whereareiam.anvil.launcher.adapter.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnection;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import me.whereareiam.anvil.capability.api.exception.ChannelUnavailableException;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Sends capability requests through a borrowed process connection without exposing its lifecycle.
 */
@RequiredArgsConstructor
public final class AgentRequestChannel implements RequestChannel {
	private final @NotNull AgentConnection connection;

	@Override
	public @Nullable <Q, R> R request(@NotNull ChannelOperation<Q, R> operation, @Nullable Q request) {
		Q checked = operation.requestType().cast(request);
		if (checked == null && operation.requestType() != Void.class)
			throw new IllegalArgumentException("Missing request for capability operation '" + operation.id() + "'");

		try {
			return connection.request(agentOperation(operation), checked);
		} catch (AgentUnavailableException unavailable) {
			throw new ChannelUnavailableException("Capability operation '" + operation.id() + "' is unavailable: "
					+ unavailable.getMessage(), unavailable);
		}
	}

	private static <Q, R> AgentOperation<Q, R> agentOperation(ChannelOperation<Q, R> operation) {
		return AgentOperation.<Q, R>builder()
				.name(operation.id())
				.requestType(operation.requestType())
				.responseType(operation.responseType())
				.timeout(operation.timeout())
				.build();
	}
}
