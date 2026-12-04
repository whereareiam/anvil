package me.whereareiam.anvil.capability.worlds.neoforge.v1_21_1;

import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import me.whereareiam.anvil.capability.worlds.agent.WorldsOperations;
import org.junit.jupiter.api.Test;

import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeoForgeWorldsOperationsTest {
	private final NeoForgeWorldsOperations operations = new NeoForgeWorldsOperations();

	@Test
	void isInstalledByTheNeoForgeAgentAsTheWorldsOperations() {
		assertTrue(ServiceLoader.load(AgentOperationProvider.class).stream()
				.anyMatch(provider -> provider.type() == NeoForgeWorldsOperations.class));
		assertEquals(WorldsOperations.NAMESPACE, operations.id());
	}

	@Test
	void servesTheServersOfMinecraft1211UntilTheNamesChangedIn12111() {
		assertTrue(operations.supports(server("1.21.1")));
		assertTrue(operations.supports(server("1.21.4")));
		assertTrue(operations.supports(server("1.21.10")));
		assertFalse(operations.supports(server("1.21")));
		assertFalse(operations.supports(server("1.20.6")));
		assertFalse(operations.supports(server("1.21.11")));
		assertFalse(operations.supports(server("26.1")));
	}

	private static AgentInfo server(String minecraftVersion) {
		return AgentInfo.builder().platform("NeoForge").version(minecraftVersion).role(AgentRole.SERVER).build();
	}
}
