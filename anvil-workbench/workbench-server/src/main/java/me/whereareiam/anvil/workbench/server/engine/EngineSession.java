package me.whereareiam.anvil.workbench.server.engine;

import me.whereareiam.anvil.workbench.protocol.WireErrors;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.model.message.Request;
import me.whereareiam.anvil.workbench.protocol.model.message.Response;
import me.whereareiam.anvil.workbench.protocol.model.message.ServerMessage;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * One engine's control connection: requests arrive one per line and run each on a virtual thread of its own, so a
 * long one, such as waiting for a process, never holds up the others; answers carry the request's number. When the
 * connection ends, everything the engine still holds on the workbench is released.
 */
public final class EngineSession {
	private final @NotNull Socket socket;
	private final @NotNull WorkbenchHost host;
	private final @NotNull String owner;
	private final @NotNull String engine;
	private final @NotNull Exposures exposures;
	private final @NotNull EngineOperations operations;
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
		this.operations = new EngineOperations(host, owner, exposures);
	}

	/**
	 * Serves the engine until its connection ends, then releases what it still holds.
	 */
	public void serve() {
		System.out.println("Engine '" + engine + "' connected from " + socket.getRemoteSocketAddress());
		try (socket; exposures) {
			InputStream input = socket.getInputStream();
			Request request;
			while ((request = WireLines.read(host.mapper(), input, Request.class)) != null) {
				Request current = request;
				Thread.ofVirtual().name("anvil-engine-" + engine).start(() -> answer(current));
			}
		} catch (IOException ended) {
			// The engine went away; its objects are released below.
		} finally {
			host.handles().releaseAll(owner).forEach(failure ->
					System.err.println("Could not release an object of engine '" + engine + "': " + failure));
			System.out.println("Engine '" + engine + "' disconnected");
		}
	}

	private void answer(Request request) {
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
