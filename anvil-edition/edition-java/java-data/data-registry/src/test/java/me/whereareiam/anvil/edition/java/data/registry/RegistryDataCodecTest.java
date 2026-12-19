package me.whereareiam.anvil.edition.java.data.registry;

import me.whereareiam.anvil.edition.java.data.registry.model.RegistryDataSource;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistryDataCodecTest {
	private static final RegistryDataSource SOURCE = RegistryDataSource.builder()
			.minecraft("1.21.11")
			.server("a".repeat(40))
			.build();

	@Test
	void readsTheRegistriesItWrote() throws IOException {
		Registry items = new Registry(VanillaRegistry.ITEM, Map.of(0, Key.minecraft("air"), 1, Key.minecraft("stone")));
		Registry parsers = new Registry(VanillaRegistry.COMMAND_ARGUMENT_TYPE, Map.of(0, Key.of("brigadier", "bool")));
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		RegistryDataCodec.writeRegistries(new ProtocolRegistries(774, SOURCE, List.of(items, parsers)), bytes);

		ProtocolRegistries read = RegistryDataCodec.readRegistries(new ByteArrayInputStream(bytes.toByteArray()));

		assertEquals(774, read.protocol());
		assertEquals(SOURCE, read.source());
		assertEquals(items.keys(), read.registry(VanillaRegistry.ITEM).keys());
		assertEquals(parsers.keys(), read.registry(VanillaRegistry.COMMAND_ARGUMENT_TYPE).keys());
		assertTrue(read.find(VanillaRegistry.MENU).isEmpty());
	}

	@Test
	void readsTheIndexItWrote() throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		RegistryDataCodec.writeIndex(new JavaRegistryData(Set.of(774, 754)), bytes);

		JavaRegistryData read = RegistryDataCodec.readIndex(new ByteArrayInputStream(bytes.toByteArray()));

		assertEquals(Set.of(754, 774), read.protocols());
	}

	@Test
	void refusesAKeyNumberedTwice() {
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> new Registry(VanillaRegistry.ITEM, Map.of(0, Key.minecraft("air"), 1, Key.minecraft("air"))));

		assertEquals("minecraft:item names two entries minecraft:air", failure.getMessage());
	}

	@Test
	void refusesANegativeId() {
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> new Registry(VanillaRegistry.MENU, Map.of(-1, Key.minecraft("anvil"))));

		assertEquals("minecraft:menu numbers minecraft:anvil -1", failure.getMessage());
	}

	@Test
	void refusesARegistryCarriedTwice() {
		Registry items = new Registry(VanillaRegistry.ITEM, Map.of(0, Key.minecraft("air")));
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> new ProtocolRegistries(774, SOURCE, List.of(items, items)));

		assertEquals("Protocol 774 carries minecraft:item twice", failure.getMessage());
	}
}
