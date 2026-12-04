package me.whereareiam.anvil.capability.ticks.neoforge;

import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import me.whereareiam.anvil.capability.ticks.agent.TicksOperations;
import org.junit.jupiter.api.Test;

import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeoForgeTicksOperationsTest {
	private final NeoForgeTicksOperations operations = new NeoForgeTicksOperations();

	@Test
	void isInstalledByTheNeoForgeAgentAsTheTicksOperations() {
		assertTrue(ServiceLoader.load(AgentOperationProvider.class).stream()
				.anyMatch(provider -> provider.type() == NeoForgeTicksOperations.class));
		assertEquals(TicksOperations.NAMESPACE, operations.id());
	}

	@Test
	void servesEveryNeoForgeReleaseSinceTheTickRateManagerKeptItsNames() {
		assertTrue(operations.supports(server("1.21.1")));
		assertTrue(operations.supports(server("1.21.11")));
		assertTrue(operations.supports(server("26.1.2")));
	}

	private static AgentInfo server(String minecraftVersion) {
		return AgentInfo.builder().platform("NeoForge").version(minecraftVersion).role(AgentRole.SERVER).build();
	}
}
