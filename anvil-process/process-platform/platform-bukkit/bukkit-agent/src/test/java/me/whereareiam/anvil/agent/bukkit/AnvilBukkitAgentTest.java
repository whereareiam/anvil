package me.whereareiam.anvil.agent.bukkit;

import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginLoadOrder;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AnvilBukkitAgentTest {
	@Test
	void isTheMainClassOfThePluginPaperAndSpigotLoad() throws IOException, InvalidDescriptionException {
		PluginDescriptionFile description = description();

		assertEquals(AnvilBukkitAgent.class.getName(), description.getMain());
		assertEquals("AnvilPlatformAgent", description.getName());
	}

	@Test
	void loadsAtStartupWithoutLegacyMaterialsOnTheOldestSupportedServer() throws IOException, InvalidDescriptionException {
		PluginDescriptionFile description = description();

		assertEquals(PluginLoadOrder.STARTUP, description.getLoad());
		assertEquals("1.16", description.getAPIVersion());
	}

	@Test
	void carriesTheModuleVersionInsteadOfItsPlaceholder() throws IOException, InvalidDescriptionException {
		assertFalse(description().getVersion().contains("${"));
	}

	private static PluginDescriptionFile description() throws IOException, InvalidDescriptionException {
		try (InputStream descriptor = AnvilBukkitAgent.class.getResourceAsStream("/plugin.yml")) {
			assertNotNull(descriptor, "The agent ships no plugin.yml");
			return new PluginDescriptionFile(descriptor);
		}
	}
}
