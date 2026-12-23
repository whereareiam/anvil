package me.whereareiam.anvil.workbench.server.session;

import lombok.Getter;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Everything one engine's run holds on the workbench, from its greeting until its control connection ends or the
 * workbench closes: the objects it names by handle, the ports it exposed and its open connections. An engine that is
 * connected twice has two sessions, and neither reaches or releases what the other holds.
 */
public final class EngineSession implements AutoCloseable {
	/**
	 * The session's random ID, which the engine's further connections name.
	 *
	 * @return session ID
	 */
	@Getter
	private final @NotNull String id = UUID.randomUUID().toString();
	private final @NotNull String token;
	private final @NotNull String engine;
	/**
	 * The objects the session holds.
	 *
	 * @return objects by handle
	 */
	@Getter
	private final @NotNull Handles handles = new Handles();
	/**
	 * The engine's services the session made reachable from the workbench.
	 *
	 * @return exposed ports
	 */
	@Getter
	private final @NotNull Exposures exposures;
	private final List<Socket> connections = new ArrayList<>();
	private boolean ending;
	private boolean closed;

	EngineSession(@NotNull String token, @NotNull String engine, @NotNull Consumer<ServerMessage> events) {
		this.token = token;
		this.engine = engine;
		this.exposures = new Exposures(events);
	}

	/**
	 * Returns whether an engine opened this session.
	 *
	 * @param token token the asking engine presented
	 * @return true when the session is that engine's
	 */
	boolean openedBy(@NotNull String token) {
		return this.token.equals(token);
	}

	/**
	 * Closes a connection of the engine with the session, unless it ends earlier.
	 *
	 * @param connection the engine's connection
	 * @throws IllegalStateException when the session has ended
	 */
	public void attach(@NotNull Socket connection) {
		synchronized (connections) {
			if (ending) throw new IllegalStateException("The engine's session has ended");

			connections.removeIf(Socket::isClosed);
			connections.add(connection);
		}
	}

	/**
	 * Releases everything the session holds, each even when another fails, and then closes its connections: the engine
	 * may be gone without a word, so nothing waits for it before its processes end. Whoever closes the session a second
	 * time waits until the first has released everything.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;

		handles.releaseAll().forEach(failure ->
				System.err.println("Could not release an object of engine '" + engine + "': " + failure));
		exposures.close();
		for (Socket connection : endConnections()) {
			try {
				connection.close();
			} catch (IOException ignored) {
				// The connection ends either way.
			}
		}
	}

	private List<Socket> endConnections() {
		synchronized (connections) {
			ending = true;
			List<Socket> open = List.copyOf(connections);
			connections.clear();

			return open;
		}
	}
}
