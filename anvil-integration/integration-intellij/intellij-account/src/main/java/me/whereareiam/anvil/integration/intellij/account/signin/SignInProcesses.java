package me.whereareiam.anvil.integration.intellij.account.signin;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/**
 * Runs the programs of one sign-in, one at a time, and passes on what they print.
 * <p>
 * Cancelling stops the running program, and no other starts after it. A program never outlives its {@link #run}.
 */
@RequiredArgsConstructor
final class SignInProcesses {
	private final @NotNull Consumer<String> output;
	private final @NotNull ProcessLauncher launcher;

	private boolean cancelled;
	private @Nullable Process process;

	/**
	 * Runs a program to its end.
	 *
	 * @param failureMessage what went wrong when the program reports a failure
	 * @throws IOException if the program cannot run or reports a failure
	 * @throws CancellationException if the sign-in was cancelled before the program ended
	 */
	void run(@NotNull ProcessBuilder builder, @NotNull String failureMessage) throws IOException, InterruptedException {
		Process child = launch(builder.redirectErrorStream(true));
		try (Closeable ignored = () -> release(child)) {
			passOnOutput(child);
			int exitCode = child.waitFor();
			checkCancelled();
			if (exitCode != 0) throw new IOException(failureMessage + ". Process exited with code " + exitCode + ".");
		}
	}

	private synchronized @NotNull Process launch(@NotNull ProcessBuilder builder) throws IOException {
		checkCancelled();
		process = launcher.start(builder);

		return process;
	}

	private void passOnOutput(@NotNull Process child) throws IOException {
		try (var lines = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = lines.readLine()) != null) {
				checkCancelled();
				output.accept(line);
			}
		}
	}

	private void release(@NotNull Process child) {
		synchronized (this) {
			process = null;
		}

		terminate(child);
	}

	synchronized boolean isCancelled() {
		return cancelled;
	}

	void checkCancelled() {
		if (isCancelled()) throw new CancellationException("Sign-in cancelled.");
	}

	void cancel() {
		Process active;
		synchronized (this) {
			cancelled = true;
			active = process;
		}

		if (active != null) terminate(active);
	}

	private static void terminate(@NotNull Process child) {
		if (!child.isAlive()) return;

		try {
			child.descendants().forEach(ProcessHandle::destroyForcibly);
		} finally {
			child.destroyForcibly();
		}
	}

	interface ProcessLauncher {
		@NotNull Process start(@NotNull ProcessBuilder builder) throws IOException;
	}
}
