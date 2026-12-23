package me.whereareiam.anvil.workbench.server.engine;

import me.whereareiam.anvil.workbench.protocol.WireErrors;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.message.model.Response;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * One engine's control connection: requests arrive one per line and, once the first one greeted the workbench, run
 * each on a virtual thread of its own, so a long one, such as waiting for a process, never holds up the others;
 * answers carry the request's number. When the connection ends, everything the engine still holds on the workbench is
 * released.
 */
public final class EngineSession {
	private final @NotNull Socket socket;
	private final @NotNull WorkbenchHost host;
	private final @NotNull String owner;
	private final @NotNull String engine;
	private final @NotNull Exposures exposures;
	private final @NotNull OutputStream output;

	/**
	 * Takes over an engine's accepted control connection.
	 *
	 * @param socket the control connection
	 * @param owner token of the engine, which owns what it holds on the workbench
	 * @param engine name the engine paired with
	 * @param host what every engine connection shares
	 * @throws IOException when the connection's output cannot be opened
	 */
	public EngineSession(
			@NotNull Socket socket,
			@NotNull String owner,
			@NotNull String engine,
			@NotNull WorkbenchHost host
	) throws IOException {
		this.socket = socket;
		this.host = host;
		this.owner = owner;
		this.engine = engine;

		this.output = socket.getOutputStream();
		this.exposures = new Exposures(this::send, host.waitingReverse());
	}

	/**
	 * Serves the engine until its connection ends, then releases what it still holds.
	 */
	public void serve() {
		System.out.println("Engine '" + engine + "' connected from " + socket.getRemoteSocketAddress());
		try (socket; exposures) {
			InputStream input = socket.getInputStream();
			Request first = WireLines.read(host.mapper(), input, Request.class);
			if (first != null) serve(first, input);
		} catch (IOException ended) {
			// The engine went away; its objects are released already.
		} finally {
			System.out.println("Engine '" + engine + "' disconnected");
		}
	}

	/**
	 * Serves an engine the workbench admits by its first request. One it refuses is told why and holds nothing, so
	 * nothing is released for it.
	 */
	private void serve(Request first, InputStream input) throws IOException {
		EngineOperations operations;
		try {
			operations = EngineOperations.admit(host, owner, exposures, first.request());
		} catch (RuntimeException refused) {
			send(new Response(first.id(), null, WireErrors.describe(refused)));
			return;
		}

		try {
			answer(first, operations);
			Request request;
			while ((request = WireLines.read(host.mapper(), input, Request.class)) != null) {
				Request current = request;
				Thread.ofVirtual().name("anvil-engine-" + engine).start(() -> answer(current, operations));
			}
		} finally {
			host.handles().releaseAll(owner).forEach(failure ->
					System.err.println("Could not release an object of engine '" + engine + "': " + failure));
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
