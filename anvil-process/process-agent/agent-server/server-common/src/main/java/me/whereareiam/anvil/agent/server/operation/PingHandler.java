package me.whereareiam.anvil.agent.server.operation;

import me.whereareiam.anvil.agent.api.model.transport.AgentPingResponse;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Reports platform identity after the endpoint authenticates a readiness request.
 */
public final class PingHandler implements AgentOperationHandler<Void, AgentPingResponse> {
	@Override
	public @NotNull AgentPingResponse execute(@NotNull PlatformAgent platform, @Nullable Void request) {
		var info = platform.info();
		return AgentPingResponse.builder()
				.platform(info.platform())
				.version(info.version())
				.role(info.role())
				.build();
	}
}
