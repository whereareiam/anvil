package me.whereareiam.anvil.runner.protocol;

import me.whereareiam.anvil.tooling.api.ToolingSession;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Versioned JSON-lines protocol. A serialized command worker owns mutations while snapshots
 * and output remain observable. Closing stdin or the JVM interrupts startup and closes the session.
 */
public final class ToolingProtocol {
	private final ToolingSession session;
	private final BufferedReader input;
	private final ToolingProtocolWriter writer;
	private final ToolingRequestReader reader = new ToolingRequestReader();
	private final ToolingCommandQueue commands;
	private final ToolingSessionEvents events;
	private final AtomicBoolean closed = new AtomicBoolean();

	/**
	 * Binds a session to a structured request/response stream.
	 * The protocol closes the session when serving ends; stream ownership remains with the caller.
	 *
	 * @param session session whose lifecycle is owned by this protocol run
	 * @param input line-delimited request input
	 * @param output protocol responses and events; must not contain application diagnostics
	 */
	public ToolingProtocol(
			@NotNull ToolingSession session,
			@NotNull Reader input,
			@NotNull PrintWriter output
	) {
		this.session = session;
		this.input = new BufferedReader(input);
		this.writer = new ToolingProtocolWriter(output);
		this.commands = new ToolingCommandQueue(writer, reader, new ToolingOperationRegistry(session));
		this.events = new ToolingSessionEvents(session, writer);
	}

	/**
	 * Serves requests until input ends, then settles work and releases the owned session.
	 * A protocol instance serves one connection and cannot be reused after completion.
	 *
	 * @throws IOException when the input cannot be read
	 */
	public void run() throws IOException {
		Thread shutdown = new Thread(this::shutdown, "anvil-tooling-shutdown");
		Runtime.getRuntime().addShutdownHook(shutdown);
		try {
			writer.ready();
			events.start();
			serve();
		} finally {
			shutdown();
			try {
				Runtime.getRuntime().removeShutdownHook(shutdown);
			} catch (IllegalStateException ignored) {
				// The JVM is already executing the registered cleanup hook.
			}
		}
	}

	private void serve() throws IOException {
		String line;
		while ((line = input.readLine()) != null) {
			ToolingRequestReader.Request request = read(line);
			if (request == null) continue;
			commands.submit(request);
			writer.queued(request.id());
		}
	}

	private @Nullable ToolingRequestReader.Request read(String line) {
		try {
			return reader.read(line);
		} catch (RuntimeException | IOException failure) {
			// A malformed request has no trustworthy correlation ID. Report it as a protocol
			// error instead of manufacturing an invalid response with an empty ID.
			writer.error(failure);
			return null;
		}
	}

	private void shutdown() {
		if (!closed.compareAndSet(false, true)) return;
		commands.shutdown();
		events.stop();
		try {
			session.close();
		} finally {
			events.publish();
		}
	}

}
