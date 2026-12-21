package me.whereareiam.anvil.runner.protocol;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Executes a connection's requests one at a time, in the order they arrived, and answers each. A request whose
 * operation cancels pending work interrupts the cancellable operation that runs and cancels the cancellable ones that
 * wait.
 */
@RequiredArgsConstructor
final class ToolingCommandQueue {
	private final @NotNull ToolingProtocolWriter writer;
	private final @NotNull ToolingRequestReader reader;
	private final @NotNull ToolingOperationRegistry operations;
	private final ExecutorService commands = Executors.newSingleThreadExecutor();
	private final ReentrantLock dispatch = new ReentrantLock();
	private long cancellation;
	private @Nullable Thread executing;
	private @Nullable ToolingOperationRegistry.Binding<?, ?> activeOperation;

	/**
	 * Queues a request behind the earlier ones, first cancelling pending work when its operation asks for that.
	 *
	 * @param request the request read from the connection
	 */
	void submit(@NotNull ToolingRequestReader.Request request) {
		var operation = operations.find(request.operation());
		long generation;
		dispatch.lock();
		try {
			if (operation != null && operation.cancelsPending()) cancelPending();
			generation = cancellation;
		} finally {
			dispatch.unlock();
		}

		commands.execute(() -> execute(request, operation, generation));
	}

	/**
	 * Stops executing: the running request is interrupted and the waiting ones are dropped.
	 */
	void shutdown() {
		commands.shutdownNow();
	}

	private void cancelPending() {
		cancellation++;
		if (executing != null && activeOperation != null && activeOperation.cancellable()) executing.interrupt();
	}

	private void execute(
			ToolingRequestReader.Request request,
			@Nullable ToolingOperationRegistry.Binding<?, ?> operation,
			long generation
	) {
		String id = request.id();
		try {
			if (operation == null) throw new IllegalArgumentException("Unknown tooling operation: " + request.operation());
			begin(operation, generation);
			writer.success(id, operation.execute(request, reader));
		} catch (IOException | RuntimeException | Error failure) {
			writer.failure(id, failure);
		} finally {
			end();
		}
	}

	private void begin(ToolingOperationRegistry.Binding<?, ?> operation, long generation) {
		dispatch.lock();
		try {
			if (operation.cancellable() && generation != cancellation)
				throw new CancellationException("Request was cancelled before execution");
			executing = Thread.currentThread();
			activeOperation = operation;
		} finally {
			dispatch.unlock();
		}
	}

	private void end() {
		dispatch.lock();
		try {
			executing = null;
			activeOperation = null;
		} finally {
			dispatch.unlock();
		}
	}
}
