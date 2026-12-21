package me.whereareiam.anvil.capability.api.history;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryCursorTest {
	private final List<String> history = new CopyOnWriteArrayList<>(List.of("before"));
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

	@Test
	void awaitsAnEntryThatArrivesLaterWithoutMovingTheCursor() {
		AtomicInteger reads = new AtomicInteger();
		HistoryCursor<String> later = new HistoryCursor<>(() -> {
			if (reads.incrementAndGet() == 3) history.addAll(List.of("join", "chat: hi"));
			return List.copyOf(history);
		});

		assertEquals("chat: hi", later.await(entry -> entry.startsWith("chat"), Duration.ofSeconds(5), () -> "no chat"));
		assertEquals(3, reads.get());
		assertEquals(List.of("join", "chat: hi"), later.unread());
	}

	@Test
	void failsWithTheMessageItReadsOnlyOnceTheTimeoutHasPassed() {
		AtomicInteger reads = new AtomicInteger();
		history.add("join");

		IllegalStateException failure = assertThrows(IllegalStateException.class,
				() -> cursor.await("chat"::equals, Duration.ofMillis(60), () -> "no chat after " + reads.incrementAndGet()));

		assertEquals("no chat after 1", failure.getMessage());
		assertEquals(List.of("join"), cursor.unread());
	}

	@Test
	void refusesATimeoutThatIsNotPositive() {
		assertThrows(IllegalArgumentException.class, () -> cursor.await("chat"::equals, Duration.ZERO, () -> "no chat"));
	}

	@Test
	void stopsWaitingWhenInterruptedAndKeepsTheInterrupt() {
		Thread.currentThread().interrupt();
		try {
			assertThrows(IllegalStateException.class, () -> cursor.await("chat"::equals, Duration.ofSeconds(5), () -> "no chat"));
			assertTrue(Thread.currentThread().isInterrupted());
		} finally {
			Thread.interrupted();
		}
	}
}
