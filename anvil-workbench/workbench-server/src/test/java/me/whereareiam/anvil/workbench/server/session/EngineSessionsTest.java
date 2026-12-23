package me.whereareiam.anvil.workbench.server.session;

import org.junit.jupiter.api.Test;

import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineSessionsTest {
	private final EngineSessions sessions = new EngineSessions();

	@Test
	void findsASessionOnlyForTheEngineThatOpenedIt() {
		EngineSession session = open("token");

		assertSame(session, sessions.find(session.id(), "token"));
		assertNull(sessions.find(session.id(), "another"));
	}

	@Test
	void endsOneSessionOfAnEngineWithoutItsOther() throws Exception {
		EngineSession ended = open("token");
		EngineSession other = open("token");
		try (Socket connection = new Socket()) {
			other.attach(connection);
			sessions.end(ended);

			assertNull(sessions.find(ended.id(), "token"));
			assertSame(other, sessions.find(other.id(), "token"));
			assertFalse(connection.isClosed());
		}
	}

	@Test
	void endsEverySessionAndOpensNoneAfterwards() throws Exception {
		EngineSession session = open("token");
		try (Socket connection = new Socket(); Socket late = new Socket()) {
			session.attach(connection);
			sessions.close();

			assertTrue(connection.isClosed());
			assertNull(sessions.find(session.id(), "token"));
			assertThrows(IllegalStateException.class, () -> session.attach(late));
			assertThrows(IllegalStateException.class, () -> open("token"));
		}
	}

	private EngineSession open(String token) {
		return sessions.open(token, "engine", event -> { });
	}
}
