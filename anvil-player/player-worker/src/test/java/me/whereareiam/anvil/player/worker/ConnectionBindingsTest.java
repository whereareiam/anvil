package me.whereareiam.anvil.player.worker;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConnectionBindingsTest {
	@Test
	void bindsEachConnectionOnceAndReleasesItWhenReplacedOrEnded() {
		List<String> events = new ArrayList<>();
		try (var connections = new ConnectionBindings()) {
			var subscription = connections.register(() -> {
				events.add("opened");
				return () -> events.add("ended");
			});
			connections.start();
			connections.start();
			connections.end();
			connections.end();
			assertEquals(List.of("opened", "ended", "opened", "ended"), events);

			connections.start();
			subscription.close();
			subscription.close();
		}
		assertEquals(List.of("opened", "ended", "opened", "ended", "opened", "ended"), events);
	}

	@Test
	void aListenerRegisteredDuringAConnectionBindsToItAtOnce() {
		List<String> events = new ArrayList<>();
		try (var connections = new ConnectionBindings()) {
			connections.start();
			connections.register(() -> {
				events.add("opened");
				return () -> events.add("ended");
			});

			assertEquals(List.of("opened"), events);
		}
		assertEquals(List.of("opened", "ended"), events);
	}

	@Test
	void closesAllRegistrationsDespiteOneCleanupFailureAndRefusesLaterConnections() {
		List<String> closed = new ArrayList<>();
		var connections = new ConnectionBindings();
		connections.register(() -> () -> closed.add("first"));
		connections.register(() -> () -> { closed.add("second"); throw new IllegalStateException("cleanup"); });
		connections.start();

		assertEquals("cleanup", assertThrows(IllegalStateException.class, connections::close).getMessage());
		assertEquals(List.of("second", "first"), closed);
		connections.close();
		assertThrows(IllegalStateException.class, connections::start);
		assertThrows(IllegalStateException.class, () -> connections.register(() -> () -> { }));
	}

	@Test
	void aFailingListenerRollsTheConnectionBackAndPreservesCleanupFailures() {
		List<String> closed = new ArrayList<>();
		AssertionError failure = new AssertionError("start failed");
		LinkageError cleanup = new LinkageError("cleanup failed");
		try (var connections = new ConnectionBindings()) {
			connections.register(() -> () -> closed.add("first"));
			connections.register(() -> () -> { closed.add("second"); throw cleanup; });
			connections.register(() -> { throw failure; });

			assertSame(failure, assertThrows(AssertionError.class, connections::start));
			assertEquals(List.of("second", "first"), closed);
			assertArrayEquals(new Throwable[]{cleanup}, failure.getSuppressed());
		}
	}
}
