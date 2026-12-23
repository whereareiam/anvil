package me.whereareiam.anvil.workbench.server.connection;

import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.WireErrors;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.message.model.EngineMessage;
import me.whereareiam.anvil.workbench.protocol.message.model.Heartbeat;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.message.model.Response;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import me.whereareiam.anvil.workbench.server.request.EngineOperations;
import me.whereareiam.anvil.workbench.server.session.EngineSession;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * One engine's control connection: requests arrive one per line and, once the first one greeted the workbench, run
 * each on a virtual thread of its own, so a long one, such as waiting for a process, never holds up the others;
 * answers carry the request's number. The greeting opens the engine's {@link EngineSession}, which ends with the
 * connection: when the engine closes it, when it breaks, or when the engine stays silent for longer than the socket's
 * read timeout although it sends heartbeats.
 */
public final class ControlConnection {
	private final @NotNull Socket socket;
	private final @NotNull String token;
	private final @NotNull String engine;
	private final @NotNull WorkbenchHost host;
	private final @NotNull OutputStream output;

	/**
	 * Takes over an engine's accepted control connection.
	 *
	 * @param socket the control connection, whose read timeout is how long the engine may stay silent
	 * @param token token of the engine
	 * @param engine name the engine paired with
	 * @param host what every engine connection shares
	 * @throws IOException when the connection's output cannot be opened
	 */
	public ControlConnection(
			@NotNull Socket socket,
			@NotNull String token,
			@NotNull String engine,
			@NotNull WorkbenchHost host
	) throws IOException {
		this.socket = socket;
		this.token = token;
		this.engine = engine;
		this.host = host;

		this.output = socket.getOutputStream();
	}

	/**
	 * Serves the engine until its connection ends, then ends its session.
	 */
	public void serve() {
		System.out.println("Engine '" + engine + "' connected from " + socket.getRemoteSocketAddress());
		try (socket) {
			InputStream input = socket.getInputStream();
			if (WireLines.read(host.mapper(), input, EngineMessage.class) instanceof Request first) serve(first, input);
		} catch (IOException ended) {
			// The engine went away; its session has ended already.
		} finally {
			System.out.println("Engine '" + engine + "' disconnected");
		}
	}

	/**
	 * Serves an engine the workbench admits by its first request. One it refuses is told why and gets no session.
	 */
	private void serve(Request first, InputStream input) throws IOException {
		Workbench workbench;
		EngineSession session;
		try {
			workbench = EngineOperations.admit(host, first.request());
			session = host.sessions().open(token, engine, this::send);
		} catch (RuntimeException refused) {
			send(new Response(first.id(), null, WireErrors.describe(refused)));
			return;
		}

		Thread heartbeat = Thread.ofVirtual().name("anvil-heartbeat-" + engine).start(this::beat);
		try {
			session.attach(socket);
			EngineOperations operations = new EngineOperations(host, workbench, session);
			answer(first, operations);
			EngineMessage message;
			while ((message = WireLines.read(host.mapper(), input, EngineMessage.class)) != null)
				if (message instanceof Request request)
					Thread.ofVirtual().name("anvil-engine-" + engine).start(() -> answer(request, operations));
		} finally {
			heartbeat.interrupt();
			host.sessions().end(session);
		}
	}

	private void beat() {
		try {
			while (!socket.isClosed()) {
				Thread.sleep(WireProtocol.HEARTBEAT);
				send(new Heartbeat());
			}
		} catch (InterruptedException ended) {
			Thread.currentThread().interrupt();
		}
	}

	private void answer(Request request, EngineOperations operations) {
		try {
			send(new Response(request.id(), host.mapper().valueToTree(operations.handle(request.request())), null));
		} catch (Throwable failure) {
			send(new Response(request.id(), null, WireErrors.describe(failure)));
		}
	}

	private void send(ServerMessage message) {
		try {
			WireLines.write(host.mapper(), output, message);
		} catch (IOException ended) {
			// The engine went away; the reading loop ends the session.
		}
	}
}
