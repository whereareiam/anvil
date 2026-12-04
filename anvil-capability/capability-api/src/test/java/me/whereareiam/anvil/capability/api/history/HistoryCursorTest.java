package me.whereareiam.anvil.capability.api.history;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HistoryCursorTest {
	private final List<String> history = new ArrayList<>(List.of("before"));
	private final HistoryCursor<String> cursor = new HistoryCursor<>(() -> List.copyOf(history));

	@Test
	void startsAtTheEndOfTheHistorySoItNeverSeesEarlierEntries() {
		assertNull(cursor.find("before"::equals));
		assertEquals(List.of(), cursor.unread());

		history.add("after");

		assertEquals(List.of("after"), cursor.unread());
	}

	@Test
	void findsWithoutMovingAndTakesPastTheEntryItFound() {
		history.addAll(List.of("join", "chat: hi", "chat: bye"));

		assertEquals("chat: hi", cursor.find(entry -> entry.startsWith("chat")));
		assertEquals("chat: hi", cursor.find(entry -> entry.startsWith("chat")));
		assertEquals("chat: hi", cursor.take(entry -> entry.startsWith("chat")));
		assertEquals("chat: bye", cursor.take(entry -> entry.startsWith("chat")));
		assertNull(cursor.take(entry -> entry.startsWith("chat")));
		assertEquals(List.of(), cursor.unread());
	}

	@Test
	void leavesTheCursorInPlaceWhenNothingMatches() {
		history.addAll(List.of("join", "leave"));

		assertNull(cursor.take("chat"::equals));
		assertEquals(List.of("join", "leave"), cursor.unread());
	}

	@Test
	void handsOutUnreadEntriesAsACopy() {
		history.add("join");

		List<String> unread = cursor.unread();
		history.add("leave");

		assertEquals(List.of("join"), unread);
		assertThrows(UnsupportedOperationException.class, () -> unread.add("chat"));
	}
}
