package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol;

import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.process.ToolingConnection;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model.ToolingExchange;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model.ToolingMessage;
import me.whereareiam.anvil.tooling.api.model.ToolingOperation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Sends requests to the runner in the order they are made and matches each answer to its request.
 * <p>
 * Nothing is sent before the runner is ready. Once the connection has closed, every open request fails with the reason,
 * and so does each later one.
 */
@RequiredArgsConstructor
final class ToolingRequests {
	private final @NotNull ToolingConnection connection;
	private final @NotNull Executor executor;
	private final @NotNull ToolingMessageCodec codec;
	private final @NotNull CompletableFuture<Void> ready = new CompletableFuture<>();

	// Guards what is open, whether more is accepted, and the order of the writes.
	private final @NotNull Map<String, Pending<?>> pending = new HashMap<>();
	private @Nullable Throwable closed;
	private @NotNull CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);

	@NotNull CompletableFuture<Void> ready() {
		return ready.copy();
	}

	/**
	 * Starts sending: the runner has announced that it is ready.
	 */
	void open() {
		ready.complete(null);
	}

	<Q, R> @NotNull ToolingExchange<R> request(@NotNull ToolingOperation<Q, R> operation, @Nullable Q payload) {
		Pending<R> request;
		try {
			String id = UUID.randomUUID().toString();
			request = new Pending<>(id, codec.write(id, operation, payload), operation.responseType());
		} catch (Exception failure) {
			return new ToolingExchange<>(CompletableFuture.completedFuture(false), CompletableFuture.failedFuture(failure));
		}

		Throwable rejection;
		synchronized (this) {
			rejection = closed;
			if (rejection == null) enqueue(request);
		}

		if (rejection != null) request.fail(rejection);

		return new ToolingExchange<>(request.submitted, request.result);
	}

	private void enqueue(@NotNull Pending<?> request) {
		pending.put(request.id, request);
		writes = writes.handle((ignored, failure) -> null).thenRunAsync(() -> write(request), executor);
		writes.exceptionally(failure -> {
			reject(request, failure);
			return null;
		});
	}

	private <T> void write(Pending<T> request) {
		Throwable rejection;
		synchronized (this) {
			rejection = closed;
			if (rejection == null && !ready.isDone())
				rejection = new IllegalStateException("Anvil is not ready for commands.");
		}

		if (rejection != null) {
			reject(request, rejection);
			return;
		}

		try {
			connection.send(request.line);
			request.submitted.complete(true);
		} catch (IOException | RuntimeException failure) {
			reject(request, failure);
		}
	}

	private void reject(Pending<?> request, Throwable failure) {
		synchronized (this) {
			pending.remove(request.id);
		}

		request.fail(failure);
	}

	/**
	 * Completes the request an answer belongs to; an answer to a request that is no longer open is ignored.
	 *
	 * @throws IOException if the answer does not have the shape its operation declares
	 */
	void complete(ToolingMessage.Response response) throws IOException {
		Pending<?> request;
		synchronized (this) {
			request = pending.remove(response.id());
		}

		if (request != null) request.complete(response);
	}

	/**
	 * Ends the connection: fails what is open and refuses what follows.
	 */
	void close(@NotNull Throwable failure) {
		List<Pending<?>> abandoned;
		synchronized (this) {
			if (closed != null) return;

			closed = failure;
			abandoned = List.copyOf(pending.values());
			pending.clear();
		}

		ready.completeExceptionally(failure);
		abandoned.forEach(request -> request.fail(failure));
	}

	@RequiredArgsConstructor
	private final class Pending<T> {
		private final @NotNull String id;
		private final @NotNull String line;
		private final @NotNull TypeReference<T> responseType;
		private final @NotNull CompletableFuture<Boolean> submitted = new CompletableFuture<>();
		private final @NotNull CompletableFuture<T> result = new CompletableFuture<>();

		private void complete(ToolingMessage.Response response) throws IOException {
			if (response.error() != null) {
				result.completeExceptionally(new IllegalStateException(response.error()));
				return;
			}

			try {
				result.complete(codec.decode(response.result(), responseType));
			} catch (Exception failure) {
				result.completeExceptionally(failure);
				throw new IOException("Invalid tooling response for request " + id, failure);
			}
		}

		private void fail(Throwable failure) {
			submitted.complete(false);
			result.completeExceptionally(failure);
		}
	}
}
