package me.whereareiam.anvil.player.worker;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeSessionBindingsTest {
	@Test
	void reattachesOncePerGenerationAndDetachesOnUnsubscribe() {
		List<String> events = new ArrayList<>();
		Session first = new Session("first");
		Session second = new Session("second");
		try (var bindings = new NativeSessionBindings<Session>()) {
			var subscription = bindings.register(nativeSession -> {
				events.add("attach " + nativeSession.name());
				return () -> events.add("close " + nativeSession.name());
			});
			assertTrue(events.isEmpty());
			bindings.attach(first);
			bindings.attach(first);
			bindings.attach(second);
			subscription.close();
			subscription.close();
			assertEquals(List.of("attach first", "close first", "attach second", "close second"), events);
		}
		assertEquals(4, events.size());
	}

	@Test
	void endsTheGenerationOfASessionWhoseConnectionEndedAndBindsTheNextSessionAgain() {
		List<String> events = new ArrayList<>();
		Session first = new Session("first");
		Session second = new Session("second");
		try (var bindings = new NativeSessionBindings<Session>()) {
			bindings.register(nativeSession -> {
				events.add("attach " + nativeSession.name());
				return () -> events.add("close " + nativeSession.name());
			});
			bindings.attach(first);
			bindings.end(first);
			bindings.end(first);
			bindings.attach(second);
			bindings.end(first);

			assertEquals(List.of("attach first", "close first", "attach second"), events);
		}
		assertEquals(List.of("attach first", "close first", "attach second", "close second"), events);
	}

	@Test
	void closesAllRegistrationsDespiteOneCleanupFailure() {
		List<String> closed = new ArrayList<>();
		var bindings = new NativeSessionBindings<Session>();
		bindings.register(ignored -> () -> closed.add("first"));
		bindings.register(ignored -> () -> { closed.add("second"); throw new IllegalStateException("cleanup"); });
		bindings.attach(new Session("only"));
		assertEquals("cleanup", assertThrows(IllegalStateException.class, bindings::close).getMessage());
		assertEquals(List.of("second", "first"), closed);
		bindings.close();
		assertThrows(IllegalStateException.class, () -> bindings.attach(new Session("only")));
	}

	@Test
	void attachmentErrorsRollbackEarlierRegistrationsAndPreserveCleanupErrors() {
		List<String> closed = new ArrayList<>();
		AssertionError failure = new AssertionError("attach failed");
		LinkageError cleanup = new LinkageError("cleanup failed");
		try (var bindings = new NativeSessionBindings<Session>()) {
			bindings.register(ignored -> () -> closed.add("first"));
			bindings.register(ignored -> () -> { closed.add("second"); throw cleanup; });
			bindings.register(ignored -> { throw failure; });
			assertSame(failure, assertThrows(AssertionError.class, () -> bindings.attach(new Session("only"))));
			assertEquals(List.of("second", "first"), closed);
			assertArrayEquals(new Throwable[]{cleanup}, failure.getSuppressed());
		}
	}

	@Test
	void runsConnectionListenersForEverySessionWithoutHandingItOut() {
		List<String> events = new ArrayList<>();
		Session first = new Session("first");
		try (var bindings = new NativeSessionBindings<Session>()) {
			bindings.registerConnection(() -> {
				events.add("opened");
				return () -> events.add("ended");
			});
			bindings.attach(first);
			bindings.end(first);
			bindings.attach(new Session("second"));

			assertEquals(List.of("opened", "ended", "opened"), events);
		}
		assertEquals(List.of("opened", "ended", "opened", "ended"), events);
	}

	/**
	 * A native session, known by identity as a library's sessions are.
	 */
	private record Session(String name) {
	}
}
