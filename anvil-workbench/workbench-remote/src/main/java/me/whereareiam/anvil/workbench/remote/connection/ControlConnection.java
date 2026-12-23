package me.whereareiam.anvil.workbench.remote.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.protocol.WireErrors;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.message.model.Heartbeat;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.message.model.Response;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javax.net.ssl.SSLSocket;

/**
 * The engine's control connection: sends requests, hands each its answer, and tells the workbench that the engine is
 * still there. When the connection ends, or the workbench stays silent for too long, every request that waits fails.
 */
final class ControlConnection implements AutoCloseable {
	private final @NotNull String workbench;
	private final @NotNull ObjectMapper mapper;
	private final @NotNull SSLSocket control;
	private final @NotNull Consumer<ReverseConnection> reverseConnections;
	private final Map<Long, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
	private final AtomicLong ids = new AtomicLong();
	private volatile boolean closed;

	/**
	 * Takes over the accepted connection and starts to receive on it.
	 *
	 * @param workbench name of the workbench, for failures
	 * @param mapper mapper of the connection
	 * @param control the connection, whose read timeout is how long the workbench may stay silent
	 * @param reverseConnections receives the connections workbench processes make to exposed ports
	 */
	ControlConnection(
			@NotNull String workbench,
			@NotNull ObjectMapper mapper,
			@NotNull SSLSocket control,
			@NotNull Consumer<ReverseConnection> reverseConnections
	) {
		this.workbench = workbench;
		this.mapper = mapper;
		this.control = control;
		this.reverseConnections = reverseConnections;

		Thread.ofPlatform().daemon().name("anvil-workbench-" + workbench).start(this::receive);
	}

	/**
	 * Sends heartbeats from now on, which a workbench expects once it opened the engine's session.
	 */
	void keepAlive() {
		Thread.ofVirtual().name("anvil-heartbeat-" + workbench).start(this::beat);
	}

	private void beat() {
		try {
			while (!closed) {
				Thread.sleep(WireProtocol.HEARTBEAT);
				WireLines.write(mapper, control.getOutputStream(), new Heartbeat());
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		} catch (IOException ended) {
			// The connection ended; the receiving loop fails what still waits.
		}
	}

	/**
	 * Sends a request whose failures include {@link IOException}, such as a file operation, and waits for its answer.
	 *
	 * @param request the request
	 * @param <R> type of its answer
	 * @return its answer
	 * @throws IOException when the request failed with one, or the connection failed
	 */
	<R extends WorkbenchAnswer> @NotNull R request(@NotNull WorkbenchRequest<R> request) throws IOException {
		long id = ids.incrementAndGet();
		CompletableFuture<Response> answer = new CompletableFuture<>();
		pending.put(id, answer);
		try {
			// Checked only after registering: an ending connection first closes, then fails the registered answers, so none is missed.
			if (closed) throw new WorkbenchException("The connection to workbench '" + workbench + "' is closed");

			WireLines.write(mapper, control.getOutputStream(), new Request(id, request));
			Response response = answer.get();
			if (response.failure() == null) return mapper.treeToValue(response.result(), request.responseType());

			Exception failure = WireErrors.restore(response.failure());
			if (failure instanceof IOException io) throw io;
			throw (RuntimeException) failure;
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new WorkbenchException("Interrupted while waiting for workbench '" + workbench + "'", interrupted);
		} catch (ExecutionException lost) {
			throw new WorkbenchException("Lost workbench '" + workbench + "': " + lost.getCause().getMessage(), lost.getCause());
		} finally {
			pending.remove(id);
		}
	}

	private void receive() {
		Throwable cause = null;
		try {
			ServerMessage message;
			while ((message = WireLines.read(mapper, control.getInputStream(), ServerMessage.class)) != null) {
				switch (message) {
					case Response response -> {
						CompletableFuture<Response> answer = pending.get(response.id());
						if (answer != null) answer.complete(response);
					}
					case ReverseConnection reverse -> reverseConnections.accept(reverse);
					case Heartbeat ignored -> {
						// Having arrived is all it says.
					}
				}
			}
		} catch (SocketTimeoutException silent) {
			cause = new IOException("the workbench fell silent", silent);
		} catch (IOException failure) {
			cause = failure;
		}

		closed = true;
		IOException lost = new IOException(cause == null ? "the workbench closed the connection" : cause.getMessage(), cause);
		pending.values().forEach(answer -> answer.completeExceptionally(lost));
		try {
			control.close();
		} catch (IOException ignored) {
			// The connection is gone either way.
		}
	}

	@Override
	public void close() throws IOException {
		closed = true;
		control.close();
	}
}
