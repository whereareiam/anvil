package me.whereareiam.anvil.capability.messages.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatLinesTest {
	@Test
	void findsTextAnywhereInAnyLine() {
		ChatLines chat = new ChatLines(List.of("Welcome, Alice", ChatLines.DELETED_MARKER, "Chat cleared"));

		assertTrue(chat.contains("Alice"));
		assertTrue(chat.contains("cleared"));
		assertTrue(chat.contains(ChatLines.DELETED_MARKER));
		assertFalse(chat.contains("secret"));
	}

	@Test
	void findsNothingInAnEmptyChat() {
		assertFalse(new ChatLines(List.of()).contains(""));
	}

	@Test
	void keepsACopyOfItsLines() {
		List<String> lines = new ArrayList<>(List.of("first"));
		ChatLines chat = new ChatLines(lines);
		lines.add("secret");

		assertEquals(List.of("first"), chat.lines());
		assertFalse(chat.contains("secret"));
	}
}
