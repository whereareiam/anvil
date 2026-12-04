package me.whereareiam.anvil.agent.neoforge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import net.neoforged.fml.common.Mod;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnvilNeoForgeAgentTest {
	@Test
	void isTheModItsDescriptorDeclares() throws IOException {
		JsonNode mod = descriptor().get("mods").get(0);

		assertEquals(AnvilNeoForgeAgent.class.getAnnotation(Mod.class).value(), mod.get("modId").asText());
	}

	@Test
	void declaresAVersionNeoForgeAccepts() throws IOException {
		String version = descriptor().get("mods").get(0).get("version").asText();

		assertTrue(Character.isDigit(version.charAt(0)), version);
	}

	@Test
	void requiresNeoForgeOnTheServerOnly() throws IOException {
		JsonNode descriptor = descriptor();
		String modId = descriptor.get("mods").get(0).get("modId").asText();
		JsonNode neoforge = descriptor.get("dependencies").get(modId).get(0);

		assertEquals("neoforge", neoforge.get("modId").asText());
		assertEquals("required", neoforge.get("type").asText());
		assertEquals("SERVER", neoforge.get("side").asText());
	}

	private static JsonNode descriptor() throws IOException {
		try (InputStream descriptor = AnvilNeoForgeAgent.class.getResourceAsStream("/META-INF/neoforge.mods.toml")) {
			assertNotNull(descriptor, "The agent ships no neoforge.mods.toml");
			return new TomlMapper().readTree(descriptor);
		}
	}
}
