package me.whereareiam.anvil.agent.server.transport;

import me.whereareiam.anvil.agent.server.api.transport.AgentServerProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class JsonLineAgentServerProviderTest {
	@Test
	void discoversThePackagedProviderWithoutTheThreadContextLoader() {
		ClassLoader previous = Thread.currentThread().getContextClassLoader();
		try {
			Thread.currentThread().setContextClassLoader(null);
			assertInstanceOf(JsonLineAgentServerProvider.class, AgentServerProvider.discover());
		} finally {
			Thread.currentThread().setContextClassLoader(previous);
		}
	}
}
