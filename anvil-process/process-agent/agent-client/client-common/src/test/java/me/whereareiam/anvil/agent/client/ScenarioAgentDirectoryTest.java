package me.whereareiam.anvil.agent.client;

import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScenarioAgentDirectoryTest {
	@Test
	void registersOneStableHandlePerProcessAndReturnsImmutableSnapshots() {
		ScenarioAgentDirectory directory = new ScenarioAgentDirectory();
		ProcessAgentClient server = directory.register("server");
		Map<String, AgentClient> snapshot = directory.agents();
		ProcessAgentClient proxy = directory.register("proxy");

		assertSame(server, directory.register("server"));
		assertSame(server, directory.require("server"));
		assertSame(proxy, directory.require("proxy"));
		assertEquals(Map.of("server", server), snapshot);
		assertThrows(UnsupportedOperationException.class, () -> snapshot.put("other", server));
		assertThrows(AgentException.class, () -> server.request(operation("before-start"), null));
	}

	private static AgentOperation<Void, Boolean> operation(String name) {
		return AgentOperation.<Void, Boolean>builder().name(name).requestType(Void.class).responseType(Boolean.class).build();
	}
}
