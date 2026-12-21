package me.whereareiam.anvil.integration.intellij.scenario.tooling.process;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owns a preparation child followed by a runner, from their start to their termination.
 */
@RequiredArgsConstructor
public final class ToolingConnection implements AutoCloseable {
	private final @NotNull Starter starter;
	private final @NotNull Executor executor;
	private final AtomicBoolean stopping = new AtomicBoolean();
	private volatile @Nullable Process child;
	private volatile @Nullable Process rebuild;
	private volatile @Nullable RunnerInput input;
	private volatile @Nullable DiagnosticReader errors;

	public boolean isStopping() {
		return stopping.get();
	}

	public synchronized @NotNull Process start(@NotNull ProcessBuilder builder) throws IOException {
		if (isStopping()) throw new IOException("Anvil launch cancelled.");

		Process process = starter.start(builder);
		child = process;
		if (isStopping()) {
			forceTermination(process);
			throw new IOException("Anvil launch cancelled.");
		}

		return process;
	}

	/**
	 * Starts a rebuild beside the running runner. Stopping the connection terminates it too.
	 *
	 * @throws IOException if the connection is stopping, a rebuild is already running, or the process cannot start
	 */
	public synchronized @NotNull Process startRebuild(@NotNull ProcessBuilder builder) throws IOException {
		if (isStopping()) throw new IOException("Anvil launch cancelled.");
		Process running = rebuild;
		if (running != null && running.isAlive()) throw new IOException("The project is already being rebuilt.");

		Process process = starter.start(builder);
		rebuild = process;

		return process;
	}

	public synchronized @NotNull Process startRunner(@NotNull ProcessBuilder builder) throws IOException {
		Process runner = start(builder);
		input = new RunnerInput(runner.getOutputStream(), this::isStopping);

		return runner;
	}

	/**
	 * Reads merged preparation output on the controlling worker until the child exits.
	 *
	 * @param process preparation child owned by this connection
	 * @param output consumer for each output line
	 * @return preparation process exit code
	 */
	public int readPreparation(@NotNull Process process, @NotNull Consumer<String> output)
			throws IOException, InterruptedException {
		readLines(process.getInputStream(), output);
		return process.waitFor();
	}

	/**
	 * Reads protocol stdout on the controlling worker and stderr concurrently.
	 * Closing the connection waits for stderr delivery and releases its reader, including after failures.
	 *
	 * @param process runner owned by this connection
	 * @param output consumer for each protocol frame
	 * @param diagnostics consumer for each diagnostic line
	 * @param failureHandler reports an unexpected diagnostic-reader failure before shutdown begins
	 * @return runner exit code
	 */
	public int readRunner(
			@NotNull Process process,
			@NotNull Consumer<String> output,
			@NotNull Consumer<String> diagnostics,
			@NotNull Consumer<Throwable> failureHandler
	) throws IOException, InterruptedException {
		DiagnosticReader reader = new DiagnosticReader(
				process.getErrorStream(), diagnostics, this::isStopping, failureHandler, this::stop);
		errors = reader;
		reader.start(executor);
		readLines(process.getInputStream(), output);

		return process.waitFor();
	}

	/**
	 * Stops the child and waits for output delivery before releasing its readers.
	 * Call from the controlling worker after output reading returns or fails.
	 *
	 * @throws IOException when reading or releasing the diagnostic stream fails
	 */
	@Override
	public void close() throws IOException {
		try (DiagnosticReader reader = errors) {
			awaitTermination();
		}
	}

	public void send(@NotNull String request) throws IOException {
		RunnerInput runner = input;
		if (runner == null) throw new IOException("Anvil is not ready for commands.");

		runner.send(request);
	}

	/**
	 * Requests termination once. When it cannot be scheduled, the child is killed here instead.
	 */
	public void stop() {
		if (!stopping.compareAndSet(false, true)) return;

		CleanupFailures.undoing(failure -> killChild(), () -> executor.execute(this::terminate));
	}

	private void killChild() {
		Process process = child;
		if (process != null && process.isAlive()) forceTermination(process);
	}

	public void awaitTermination() {
		Process process = child;
		if (process == null || !process.isAlive()) return;

		try {
			stop();
		} finally {
			awaitExit(process);
		}
	}

	private static void awaitExit(@NotNull Process process) {
		boolean interrupted = false;
		try {
			while (process.isAlive()) {
				try {
					process.waitFor();
				} catch (InterruptedException failure) {
					interrupted = true;
					forceTermination(process);
				}
			}
		} finally {
			if (interrupted) Thread.currentThread().interrupt();
		}
	}

	private void terminate() {
		Process building = rebuild;
		if (building != null && building.isAlive()) forceTermination(building);

		Process process = child;
		if (process == null) return;

		try {
			RunnerInput runner = input;
			if (runner == null || !runner.end()) process.destroy();
			if (process.waitFor(30, TimeUnit.SECONDS)) return;

			process.destroy();
			process.waitFor(10, TimeUnit.SECONDS);
		} catch (IOException failure) {
			process.destroy();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			process.destroy();
		} finally {
			if (process.isAlive()) forceTermination(process);
		}
	}

	private static void forceTermination(Process process) {
		try {
			process.descendants().forEach(ProcessHandle::destroyForcibly);
		} catch (UnsupportedOperationException ignored) {
			// In-memory process fixtures may not expose native process handles.
		} finally {
			process.destroyForcibly();
		}
	}

	private static void readLines(@NotNull InputStream stream, @NotNull Consumer<String> output) throws IOException {
		try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
			DiagnosticReader.readLines(reader, output);
		}
	}

	/**
	 * Starts a process from its command.
	 */
	@FunctionalInterface
	public interface Starter {
		@NotNull Process start(@NotNull ProcessBuilder builder) throws IOException;
	}
}
