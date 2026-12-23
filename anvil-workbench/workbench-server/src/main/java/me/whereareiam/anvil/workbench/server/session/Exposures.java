package me.whereareiam.anvil.workbench.server.session;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Makes addresses on the engine's machine reachable from the workbench, such as a session server a test runs: the
 * workbench listens on the same loopback port, and every connection to it is carried back to the engine, which
 * opens a reverse stream for it.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class Exposures implements AutoCloseable {
	/**
	 * Sends an event to the engine.
	 */
	private final @NotNull Consumer<ServerMessage> events;
	private final Map<String, Socket> waiting = new HashMap<>();
	private final List<ServerSocket> listeners = new ArrayList<>();
	private boolean closed;

	/**
	 * Listens on a loopback port and announces every connection to the engine.
	 *
	 * @param port port the engine's service listens on
	 * @throws IOException when the workbench cannot listen on that port
	 * @throws IllegalStateException when the session has ended
	 */
	public synchronized void expose(int port) throws IOException {
		if (closed) throw new IllegalStateException("The engine's session has ended");

		ServerSocket listener = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
		listeners.add(listener);
		Thread.ofVirtual().name("anvil-expose-" + port).start(() -> {
			while (!listener.isClosed()) {
				try {
					Socket accepted = listener.accept();
					announce(accepted, port);
				} catch (IOException closed) {
					return;
				}
			}
		});
	}

	private void announce(Socket accepted, int port) throws IOException {
		String id = UUID.randomUUID().toString();
		if (await(id, accepted)) events.accept(new ReverseConnection(id, port));
		else accepted.close();
	}

	private synchronized boolean await(String id, Socket accepted) {
		if (closed) return false;

		waiting.put(id, accepted);
		return true;
	}

	/**
	 * Hands over a connection that waits for its reverse stream.
	 *
	 * @param id ID the engine was told
	 * @return the connection, or null when none waits under that ID
	 */
	public synchronized @Nullable Socket take(@NotNull String id) {
		return waiting.remove(id);
	}

	@Override
	public synchronized void close() {
		closed = true;
		for (ServerSocket listener : listeners) {
			try {
				listener.close();
			} catch (IOException ignored) {
				// Closing a listener only stops new connections.
			}
		}
		listeners.clear();
		for (Socket socket : waiting.values()) {
			try {
				socket.close();
			} catch (IOException ignored) {
				// The connection ends either way.
			}
		}
		waiting.clear();
	}
}
