package me.whereareiam.anvil.agent.bungeecord;

import net.md_5.bungee.api.plugin.PluginDescription;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AnvilBungeeCordAgentTest {
	@Test
	void isTheMainClassOfThePluginBungeeCordLoads() throws IOException {
		PluginDescription description = description();

		assertEquals(AnvilBungeeCordAgent.class.getName(), description.getMain());
		assertEquals("AnvilPlatformAgent", description.getName());
	}

	@Test
	void carriesTheModuleVersionInsteadOfItsPlaceholder() throws IOException {
		assertFalse(description().getVersion().contains("${"));
	}

	private static PluginDescription description() throws IOException {
		Constructor constructor = new Constructor(PluginDescription.class, new LoaderOptions());
		constructor.getPropertyUtils().setSkipMissingProperties(true);
		try (InputStream descriptor = AnvilBungeeCordAgent.class.getResourceAsStream("/bungee.yml")) {
			assertNotNull(descriptor, "The agent ships no bungee.yml");
			return new Yaml(constructor).load(descriptor);
		}
	}
}
