package me.whereareiam.anvil.capability.network.neoforge.v1_21_1;

import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import me.whereareiam.anvil.capability.network.agent.NetworkOperations;
import org.junit.jupiter.api.Test;

import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeoForgeNetworkOperationsTest {
	private final NeoForgeNetworkOperations operations = new NeoForgeNetworkOperations();

	@Test
	void isInstalledByTheNeoForgeAgentAsTheNetworkOperations() {
		assertTrue(ServiceLoader.load(AgentOperationProvider.class).stream()
				.anyMatch(provider -> provider.type() == NeoForgeNetworkOperations.class));
		assertEquals(NetworkOperations.NAMESPACE, operations.id());
	}

	@Test
	void servesTheReleasesUntil1_21_11WhoseNetworkRegistryKeptItsShape() {
		assertTrue(operations.supports(server("1.21.1")));
		assertTrue(operations.supports(server("1.21.10")));
		assertFalse(operations.supports(server("1.21.11")));
		assertFalse(operations.supports(server("1.20.6")));
	}

	private static AgentInfo server(String minecraftVersion) {
		return AgentInfo.builder().platform("NeoForge").version(minecraftVersion).role(AgentRole.SERVER).build();
	}
}
