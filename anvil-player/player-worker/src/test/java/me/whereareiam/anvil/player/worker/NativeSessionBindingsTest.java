package me.whereareiam.anvil.player.worker;

import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeSessionBindingsTest {
	private static final SessionPort<Session> PORT = () -> Session.class;

	@Test
	void reattachesOncePerGenerationAndDetachesOnUnsubscribe() {
		List<String> events = new ArrayList<>();
		Session first = new Session("first");
		Session second = new Session("second");
		try (var bindings = bindings()) {
			var subscription = bindings.sessions(PORT).bind(nativeSession -> {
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
		try (var bindings = bindings()) {
			bindings.sessions(PORT).bind(nativeSession -> {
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
		var bindings = bindings();
		bindings.sessions(PORT).bind(ignored -> () -> closed.add("first"));
		bindings.sessions(PORT).bind(ignored -> () -> { closed.add("second"); throw new IllegalStateException("cleanup"); });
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
		try (var bindings = bindings()) {
			bindings.sessions(PORT).bind(ignored -> () -> closed.add("first"));
			bindings.sessions(PORT).bind(ignored -> () -> { closed.add("second"); throw cleanup; });
			bindings.sessions(PORT).bind(ignored -> { throw failure; });
			assertSame(failure, assertThrows(AssertionError.class, () -> bindings.attach(new Session("only"))));
			assertEquals(List.of("second", "first"), closed);
			assertArrayEquals(new Throwable[]{cleanup}, failure.getSuppressed());
		}
	}

	@Test
	void runsConnectionListenersForEverySessionWithoutHandingItOut() {
		List<String> events = new ArrayList<>();
		Session first = new Session("first");
		try (var bindings = bindings()) {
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

	@Test
	void handsTheCurrentConnectedSessionToAPortOfItsTypeOrASupertype() {
		Session first = new Session("first");
		Session second = new Session("second");
		List<Session> connected = new ArrayList<>(List.of(first, second));
		try (var bindings = new NativeSessionBindings<>(Session.class, connected::contains)) {
			NativeSessions<Session> sessions = bindings.sessions(PORT);
			NativeSessions<Record> records = bindings.sessions(() -> Record.class);
			assertThrows(IllegalStateException.class, sessions::current);

			bindings.attach(first);
			bindings.attach(second);
			assertSame(second, sessions.current());
			assertSame(second, records.current());
			assertTrue(sessions.isCurrent(second));
			assertFalse(sessions.isCurrent(first));

			connected.remove(second);
			assertThrows(IllegalStateException.class, sessions::current);
			assertTrue(sessions.isCurrent(second), "A session stays current until its generation ends");

			bindings.end(second);
			assertFalse(sessions.isCurrent(second));
		}
	}

	@Test
	void refusesAPortOfAnotherSessionType() {
		try (var bindings = bindings()) {
			var refused = assertThrows(ProtocolUnavailableException.class,
					() -> bindings.sessions(() -> Integer.class));

			assertEquals("requires native session java.lang.Integer, but the player's sessions are "
					+ Session.class.getName(), refused.getMessage());
		}
	}

	private static NativeSessionBindings<Session> bindings() {
		return new NativeSessionBindings<>(Session.class, session -> true);
	}

	/**
	 * A native session, known by identity as a library's sessions are.
	 */
	private record Session(String name) {
	}
}
