package me.whereareiam.anvil.tooling.extension.api.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolingArgumentsTest {
	private static final ToolingArguments ARGUMENTS = new ToolingArguments(Map.of(
			"name", "Alice",
			"count", "42",
			"speed", "0.15",
			"sprint", "true"
	));

	@Test
	void readsEachValueAsItsInputType() {
		assertEquals("Alice", ARGUMENTS.text("name"));
		assertEquals(42, ARGUMENTS.integer("count"));
		assertEquals(new BigDecimal("0.15"), ARGUMENTS.decimal("speed"));
		assertTrue(ARGUMENTS.booleanValue("sprint"));
		assertFalse(ARGUMENTS.booleanValue("name"));
	}

	@Test
	void refusesAMissingValueUnlessItIsOptional() {
		NoSuchElementException failure = assertThrows(NoSuchElementException.class, () -> ARGUMENTS.text("world"));

		assertEquals("No value for input 'world'", failure.getMessage());
		assertThrows(NoSuchElementException.class, () -> ARGUMENTS.integer("world"));
		assertNull(ARGUMENTS.optionalText("world"));
		assertEquals("Alice", ARGUMENTS.optionalText("name"));
	}

	@Test
	void keepsACopyOfTheValues() {
		Map<String, String> values = new HashMap<>(Map.of("name", "Alice"));
		ToolingArguments arguments = new ToolingArguments(values);
		values.put("name", "Bob");

		assertEquals("Alice", arguments.text("name"));
	}
}
