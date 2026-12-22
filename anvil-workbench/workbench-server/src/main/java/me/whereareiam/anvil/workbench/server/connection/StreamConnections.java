package me.whereareiam.anvil.workbench.server.connection;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.connection.model.Accepted;
import me.whereareiam.anvil.workbench.protocol.connection.model.Refused;
import me.whereareiam.anvil.workbench.protocol.connection.model.Upload;
import me.whereareiam.anvil.workbench.protocol.connection.model.Uploaded;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import me.whereareiam.anvil.workbench.server.handle.HandleKind;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Path;

/**
 * Serves the stream connections of a paired engine: it relays the standard streams of a process, receives an
 * upload, or carries a tunnel or a reverse stream, and answers each connection's header.
 */
@RequiredArgsConstructor
public final class StreamConnections {
	private final @NotNull WorkbenchHost host;

	/**
	 * Relays the standard streams of a JVM the workbench launched, or the console of a process execution.
	 *
	 * @param socket the engine's connection
	 * @param token token of the engine that owns the process
	 * @param handle handle of the process
	 * @throws IOException when the connection fails
	 */
	public void stdio(@NotNull Socket socket, @NotNull String token, @NotNull String handle) throws IOException {
		if (host.handles().holds(token, handle, HandleKind.LAUNCHED)) {
			Process process = host.handles().get(token, handle, HandleKind.LAUNCHED);
			accept(socket);
			StreamPipes.copy("anvil-stdout", process.getInputStream(), socket.getOutputStream(), socket);
			StreamPipes.copy("anvil-stdin", socket.getInputStream(), process.getOutputStream(), process.getOutputStream());
			return;
		}

		ProcessExecution execution = host.handles().get(token, handle, HandleKind.EXECUTION);
		accept(socket);
		StreamPipes.copy("anvil-output", execution.output(), socket.getOutputStream(), socket);
		StreamPipes.copy("anvil-input", socket.getInputStream(), execution.input(), execution.input());
	}

	/**
	 * Relays the standard error of a JVM the workbench launched.
	 *
	 * @param socket the engine's connection
	 * @param token token of the engine that owns the JVM
	 * @param handle handle of the JVM
	 * @throws IOException when the connection fails
	 */
	public void stderr(@NotNull Socket socket, @NotNull String token, @NotNull String handle) throws IOException {
		Process process = host.handles().get(token, handle, HandleKind.LAUNCHED);
		accept(socket);
		StreamPipes.copy("anvil-stderr", process.getErrorStream(), socket.getOutputStream(), socket);
	}

	/**
	 * Receives a file or zipped directory the engine stores, and answers where the workbench keeps it.
	 *
	 * @param socket the engine's connection
	 * @param upload what the engine uploads
	 * @throws IOException when the connection fails or the content does not match its hash
	 */
	public void upload(@NotNull Socket socket, @NotNull Upload upload) throws IOException {
		try (socket) {
			accept(socket);
			Path stored = host.uploads().receive(upload.sha256(), upload.name(), upload.directory(),
					new BoundedInput(socket.getInputStream(), upload.size()));
			WireLines.write(host.mapper(), socket.getOutputStream(), new Uploaded(stored));
		}
	}

	/**
	 * Connects to an address on the workbench's own loopback, such as a process's game or agent port, and relays it.
	 *
	 * @param socket the engine's connection
	 * @param port loopback port to connect to
	 * @throws IOException when the connection fails
	 */
	public void tunnel(@NotNull Socket socket, int port) throws IOException {
		Socket target = new Socket();
		try {
			target.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000);
		} catch (IOException unreachable) {
			target.close();
			refuse(socket, "Nothing listens on port " + port + " of the workbench");
			return;
		}

		accept(socket);
		relay(socket, target);
	}

	/**
	 * Carries a connection to a port the engine exposed back to the engine, on the reverse stream it opened for it.
	 *
	 * @param socket the engine's reverse stream
	 * @param id ID of the waiting connection
	 * @throws IOException when the connection fails
	 */
	public void reverse(@NotNull Socket socket, @NotNull String id) throws IOException {
		Socket waiting = host.waitingReverse().remove(id);
		if (waiting == null) {
			refuse(socket, "No connection waits under " + id);
			return;
		}

		accept(socket);
		relay(socket, waiting);
	}

	/**
	 * Accepts a connection's header.
	 *
	 * @param socket the connection
	 * @throws IOException when the answer cannot be written
	 */
	public void accept(@NotNull Socket socket) throws IOException {
		WireLines.write(host.mapper(), socket.getOutputStream(), new Accepted());
	}

	/**
	 * Refuses a connection's header with the reason, and closes the connection.
	 *
	 * @param socket the connection
	 * @param reason why the workbench refuses it
	 * @throws IOException when the answer cannot be written
	 */
	public void refuse(@NotNull Socket socket, @NotNull String reason) throws IOException {
		try (socket) {
			WireLines.write(host.mapper(), socket.getOutputStream(), new Refused(reason));
		}
	}

	private static void relay(Socket engine, Socket local) throws IOException {
		StreamPipes.copy("anvil-relay", engine.getInputStream(), local.getOutputStream(), local);
		StreamPipes.copy("anvil-relay", local.getInputStream(), engine.getOutputStream(), engine);
	}
}
