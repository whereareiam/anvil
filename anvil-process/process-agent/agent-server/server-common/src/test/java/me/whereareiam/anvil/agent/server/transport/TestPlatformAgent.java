package me.whereareiam.anvil.agent.server.transport;

import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import org.jetbrains.annotations.NotNull;

/**
 * The platform agent of the transport tests: the proxy platform {@code test} of version {@code 1}, which accepts only
 * the command {@code accepted}.
 */
final class TestPlatformAgent implements PlatformAgent {
	@Override
	public @NotNull AgentInfo info() {
		return AgentInfo.builder().platform("test").version("1").role(AgentRole.PROXY).build();
	}

	@Override
	public boolean executeCommand(@NotNull String command) {
		return command.equals("accepted");
	}
}
