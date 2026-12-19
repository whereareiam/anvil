package me.whereareiam.anvil.edition.java.data.registry.generator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegistryReportTest {
	private static final ObjectMapper JSON = new ObjectMapper();

	@Test
	void keepsTheCarriedRegistriesByEntryId() throws Exception {
		JsonNode report = JSON.readTree("""
				{
				  "minecraft:menu": {"entries": {
				    "minecraft:generic_9x1": {"protocol_id": 0},
				    "minecraft:anvil": {"protocol_id": 7}
				  }},
				  "minecraft:painting_variant": {"entries": {"minecraft:kebab": {"protocol_id": 0}}}
				}
				""");

		assertEquals(Map.of(VanillaRegistry.MENU, Map.of(0, Key.minecraft("generic_9x1"), 7, Key.minecraft("anvil"))),
				RegistryReport.registries("1.21.11", report));
	}

	@Test
	void refusesAnEntryWithoutItsId() throws Exception {
		JsonNode report = JSON.readTree("""
				{"minecraft:item": {"entries": {"minecraft:air": {}}}}
				""");

		IllegalStateException failure = assertThrows(IllegalStateException.class,
				() -> RegistryReport.registries("1.21.11", report));

		assertEquals("1.21.11 minecraft:item numbers minecraft:air with no protocol_id", failure.getMessage());
	}

	@Test
	void refusesTwoEntriesOfOneId() throws Exception {
		JsonNode report = JSON.readTree("""
				{"minecraft:item": {"entries": {
				  "minecraft:air": {"protocol_id": 0},
				  "minecraft:stone": {"protocol_id": 0}
				}}}
				""");

		IllegalStateException failure = assertThrows(IllegalStateException.class,
				() -> RegistryReport.registries("1.21.11", report));

		assertEquals("1.21.11 minecraft:item numbers two entries 0", failure.getMessage());
	}
}
