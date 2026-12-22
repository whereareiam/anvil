package me.whereareiam.anvil.tooling.api.action.type;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ActionTargetTypeTest {
	@Test
	void findsATargetTypeByItsWordInAnyLetterCase() {
		for (ActionTargetType type : ActionTargetType.values()) {
			assertEquals(type, ActionTargetType.of(type.word()));
			assertEquals(type, ActionTargetType.of(type.word().toUpperCase()));
		}
	}

	@Test
	void refusesAWordNoTargetTypeHas() {
		assertEquals("Unknown action target type: server",
				assertThrows(IllegalArgumentException.class, () -> ActionTargetType.of("server")).getMessage());
	}
}
