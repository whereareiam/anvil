package me.whereareiam.anvil.player.api.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KeyTest {
	@Test
	void readsTextWithoutANamespaceInTheMinecraftNamespace() {
		assertEquals(Key.minecraft("zombie"), Key.parse("zombie"));
		assertEquals(Key.minecraft("zombie"), Key.parse("minecraft:zombie"));
		assertEquals(Key.of("example", "block/lobby"), Key.parse("example:block/lobby"));
	}

	@Test
	void writesItsNamespaceAndPathSeparatedByAColon() {
		assertEquals("minecraft:entity.player.levelup", Key.parse("entity.player.levelup").toString());
		assertEquals("example:ticket", Key.of("example", "ticket").toString());
	}

	@Test
	void tellsKeysOfOtherNamespacesApart() {
		assertNotEquals(Key.minecraft("ticket"), Key.of("example", "ticket"));
	}

	@Test
	void refusesCharactersTheGameRefuses() {
		assertThrows(IllegalArgumentException.class, () -> Key.parse("Example:ticket"));
		assertThrows(IllegalArgumentException.class, () -> Key.parse(":ticket"));
		assertThrows(IllegalArgumentException.class, () -> Key.of("example/sub", "ticket"));
		assertThrows(IllegalArgumentException.class, () -> Key.minecraft("two words"));
		assertThrows(IllegalArgumentException.class, () -> Key.parse("example:a:b"));
	}
}
