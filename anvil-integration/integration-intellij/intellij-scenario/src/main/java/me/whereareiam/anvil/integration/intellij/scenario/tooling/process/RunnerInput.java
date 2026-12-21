package me.whereareiam.anvil.integration.intellij.scenario.tooling.process;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.NotNull;

/**
 * Writes commands to a runner, and ends its input so it can stop gracefully.
 */
final class RunnerInput {
	private final @NotNull BufferedWriter writer;
	private final @NotNull BooleanSupplier stopping;
	// Apart from the connection's monitor: a write blocked on a hung runner must not prevent its termination.
	private final @NotNull ReentrantLock writes = new ReentrantLock();

	RunnerInput(@NotNull OutputStream stream, @NotNull BooleanSupplier stopping) {
		writer = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8));
		this.stopping = stopping;
	}

	void send(@NotNull String request) throws IOException {
		writes.lock();
		try {
			if (stopping.getAsBoolean()) throw new IOException("Anvil is not ready for commands.");

			writer.write(request);
			writer.newLine();
			writer.flush();
		} finally {
			writes.unlock();
		}
	}

	/**
	 * Ends the input, unless a write is still blocked after a short wait: the runner is then not reading, and only
	 * destroying it breaks the pipe and releases that write.
	 *
	 * @return whether the input ended
	 */
	boolean end() throws IOException, InterruptedException {
		if (!writes.tryLock(1, TimeUnit.SECONDS)) return false;

		try {
			writer.close();
		} finally {
			writes.unlock();
		}

		return true;
	}
}
