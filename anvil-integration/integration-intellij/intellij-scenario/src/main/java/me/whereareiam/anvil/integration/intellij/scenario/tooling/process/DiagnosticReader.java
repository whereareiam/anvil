package me.whereareiam.anvil.integration.intellij.scenario.tooling.process;

import org.jetbrains.annotations.NotNull;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Reads a runner's error output beside its protocol output.
 * <p>
 * An unexpected failure is reported and stops the connection. Closing the reader waits for the last line's delivery.
 */
final class DiagnosticReader implements AutoCloseable {
	private final @NotNull BufferedReader reader;
	private final @NotNull Consumer<String> output;
	private final @NotNull BooleanSupplier stopping;
	private final @NotNull Consumer<Throwable> failures;
	private final @NotNull Runnable stop;
	private final @NotNull CompletableFuture<Void> completed = new CompletableFuture<>();

	DiagnosticReader(
			@NotNull InputStream stream,
			@NotNull Consumer<String> output,
			@NotNull BooleanSupplier stopping,
			@NotNull Consumer<Throwable> failures,
			@NotNull Runnable stop
	) {
		reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
		this.output = output;
		this.stopping = stopping;
		this.failures = failures;
		this.stop = stop;
	}

	/**
	 * Delivers every line a reader has, until its end.
	 */
	static void readLines(@NotNull BufferedReader reader, @NotNull Consumer<String> output) throws IOException {
		String line;
		while ((line = reader.readLine()) != null) output.accept(line);
	}

	void start(@NotNull Executor executor) {
		CleanupFailures.undoing(
				failure -> completed.completeExceptionally(failure),
				() -> executor.execute(this::read));
	}

	private void read() {
		Throwable failure = CleanupFailures.attempt(() -> readLines(reader, output), null);
		if (failure == null || stopping.getAsBoolean() && failure instanceof IOException) {
			completed.complete(null);
			return;
		}

		CleanupFailures.attempt(() -> failures.accept(failure), failure);
		CleanupFailures.attempt(stop::run, failure);
		completed.completeExceptionally(failure);
	}

	@Override
	public void close() throws IOException {
		try (BufferedReader owned = reader) {
			completed.join();
		} catch (CompletionException failure) {
			rethrow(failure);
		}
	}

	private static void rethrow(CompletionException failure) throws IOException {
		Throwable cause = failure.getCause();
		for (Throwable suppressed : failure.getSuppressed()) CleanupFailures.add(cause, suppressed);

		switch (cause) {
			case IOException io -> throw io;
			case RuntimeException runtime -> throw runtime;
			case Error error -> throw error;
			default -> throw new IOException("Could not read tooling diagnostics", cause);
		}
	}
}
