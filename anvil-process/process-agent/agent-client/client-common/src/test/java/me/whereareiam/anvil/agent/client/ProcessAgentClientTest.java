package me.whereareiam.anvil.agent.client;

import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessAgentClientTest {

	@Test
	void refreshesBorrowedAgentHandlesAndClosesBothGenerationsExactlyOnce() {
		List<String> calls = new ArrayList<>();
		ProcessAgentClient borrowed = new ProcessAgentClient();
		borrowed.attach(agent("old", calls));
		borrowed.request(operation("before"), null);
		borrowed.close();
		assertThrows(AgentException.class, () -> borrowed.request(operation("during"), null));
		borrowed.attach(agent("new", calls));
		borrowed.request(operation("after"), null);
		borrowed.close();
		borrowed.close();

		assertEquals(List.of("old:before", "old:close", "new:after", "new:close"), calls);
		assertThrows(AgentException.class, () -> borrowed.request(operation("closed"), null));
	}

	@Test
	void reportsUnavailableConnectionsAcrossRestarts() {
		ProcessAgentClient client = new ProcessAgentClient();
		assertFalse(client.available());
		assertThrows(AgentUnavailableException.class, () -> client.request(operation("probe"), null));

		List<String> calls = new ArrayList<>();
		client.attach(agent("first", calls));
		assertTrue(client.available());
		assertTrue(client.request(operation("probe"), null));
		client.close();
		assertFalse(client.available());
		assertThrows(AgentUnavailableException.class, () -> client.request(operation("probe"), null));

		client.attach(agent("second", calls));
		assertTrue(client.available());
		assertTrue(client.request(operation("probe"), null));
		client.close();
		assertFalse(client.available());
		assertEquals(List.of("first:probe", "first:close", "second:probe", "second:close"), calls);
	}

	@Test
	void preservesAttachmentFailureWhenClosingTheRejectedConnectionAlsoFails() {
		List<String> calls = new ArrayList<>();
		IllegalArgumentException cleanup = new IllegalArgumentException("Rejected transport cleanup failed");
		AgentClient rejected = (AgentClient) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[]{AgentClient.class}, (proxy, method, arguments) -> {
					if (method.getName().equals("close")) throw cleanup;
					throw new AssertionError("Rejected connection must not handle requests");
				});

		try (ProcessAgentClient borrowed = new ProcessAgentClient()) {
			borrowed.attach(agent("active", calls));
			var failure = assertThrows(IllegalStateException.class, () -> borrowed.attach(rejected));
			assertEquals("Close the current agent connection before attaching another", failure.getMessage());
			assertArrayEquals(new Throwable[]{cleanup}, failure.getSuppressed());
			borrowed.request(operation("still-connected"), null);
		}

		assertEquals(List.of("active:still-connected", "active:close"), calls);
	}

	private AgentClient agent(String generation, List<String> calls) {
		return (AgentClient) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AgentClient.class},
				(proxy, method, arguments) -> {
					if (method.getName().equals("available")) return true;
					calls.add(generation + ":" + (arguments != null && arguments[0] instanceof AgentOperation<?, ?> operation
							? operation.name() : method.getName()));
					return method.getName().equals("request") ? true : null;
				});
	}

	private static AgentOperation<Void, Boolean> operation(String name) {
		return AgentOperation.<Void, Boolean>builder().name(name).requestType(Void.class).responseType(Boolean.class).build();
	}
}
