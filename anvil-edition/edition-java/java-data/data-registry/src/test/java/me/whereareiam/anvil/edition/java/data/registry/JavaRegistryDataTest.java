package me.whereareiam.anvil.edition.java.data.registry;

import me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException;
import me.whereareiam.anvil.edition.java.data.registry.model.RegistryDataSource;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaRegistryDataTest {
	private static final JavaRegistryData DATA = JavaRegistryData.shipped();

	@Test
	void shipsRegistryDataForEveryPinnedProtocol() {
		assertEquals(Set.of(754, 756, 758, 762, 766, 767, 774, 775, 776, 777), DATA.protocols());
	}

	@Test
	void carriesTheRegistriesEveryProtocolHas() {
		for (int protocol : DATA.protocols()) {
			ProtocolRegistries registries = DATA.require(protocol);

			assertEquals(protocol, registries.protocol());
			for (VanillaRegistry registry : Set.of(VanillaRegistry.ENTITY_TYPE, VanillaRegistry.MOB_EFFECT,
					VanillaRegistry.MENU, VanillaRegistry.ITEM, VanillaRegistry.SOUND_EVENT))
				assertTrue(registries.find(registry).isPresent(), "Protocol " + protocol + " has no " + registry.key());
			Registry items = registries.registry(VanillaRegistry.ITEM);
			assertEquals(Optional.of(Key.minecraft("air")), items.key(0), "Protocol " + protocol + " starts with no air");
			assertTrue(items.id(Key.minecraft("diamond")).isPresent(), "Protocol " + protocol + " has no diamond");
		}
	}

	@Test
	void carriesTheArgumentTypesFromMinecraft119On() {
		assertTrue(DATA.require(758).find(VanillaRegistry.COMMAND_ARGUMENT_TYPE).isEmpty());
		assertEquals(Optional.of(Key.of("brigadier", "bool")),
				DATA.require(762).registry(VanillaRegistry.COMMAND_ARGUMENT_TYPE).key(0));
	}

	@Test
	void reportsARegistryTheProtocolDoesNotHave() {
		RegistryDataUnavailableException failure = assertThrows(RegistryDataUnavailableException.class,
				() -> DATA.require(754).registry(VanillaRegistry.COMMAND_ARGUMENT_TYPE));

		assertEquals(754, failure.protocol());
		assertEquals("No registry data for protocol 754: Minecraft 1.16.5 reports no registry "
				+ "minecraft:command_argument_type", failure.getMessage());
	}

	@Test
	void namesEntriesByIdAndFindsThemByKey() {
		Registry items = DATA.require(774).registry(VanillaRegistry.ITEM);

		assertEquals(Optional.of(Key.minecraft("stone")), items.key(1));
		assertEquals(OptionalInt.of(1), items.id(Key.minecraft("stone")));
		assertTrue(items.key(-1).isEmpty());
		assertTrue(items.key(items.keys().size()).isEmpty());
		assertTrue(items.id(Key.minecraft("no_such_item")).isEmpty());
	}

	@Test
	void numbersEntriesDifferentlyInEachProtocol() {
		Registry old = DATA.require(754).registry(VanillaRegistry.ITEM);
		Registry current = DATA.require(774).registry(VanillaRegistry.ITEM);
		int emerald = old.id(Key.minecraft("emerald")).orElseThrow();

		assertNotEquals(emerald, current.id(Key.minecraft("emerald")).orElseThrow());
		assertEquals(Optional.of(Key.minecraft("emerald")), old.key(emerald));
	}

	@Test
	void numbersEffectsFromOneUntilMinecraft1205() {
		assertEquals(OptionalInt.of(1), DATA.require(762).registry(VanillaRegistry.MOB_EFFECT).id(Key.minecraft("speed")));
		assertEquals(OptionalInt.of(0), DATA.require(766).registry(VanillaRegistry.MOB_EFFECT).id(Key.minecraft("speed")));
	}

	@Test
	void refusesAProtocolAnvilDoesNotSupport() {
		RegistryDataUnavailableException failure = assertThrows(RegistryDataUnavailableException.class,
				() -> DATA.require(340));

		assertEquals(340, failure.protocol());
		assertTrue(failure.getMessage().startsWith("No registry data for protocol 340: Anvil supports no such protocol"),
				failure.getMessage());
		assertTrue(DATA.find(340).isEmpty());
	}

	@Test
	void readsEachProtocolOnce() {
		assertSame(DATA.require(775), DATA.require(775));
	}

	@Test
	void namesTheServerTheDataCameFrom() {
		assertEquals(RegistryDataSource.builder()
				.minecraft("1.16.5")
				.server("1b557e7b033b583cd9f66746b7a9ab1ec1673ced")
				.build(), DATA.require(754).source());
	}
}
