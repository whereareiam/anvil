package me.whereareiam.anvil.environment.execution.local.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Controls one host process tree and its standard streams.
 */
@RequiredArgsConstructor
public final class LocalProcess implements ProcessExecution {
	private static final Duration SIGNAL_TIMEOUT = Duration.ofSeconds(10);

	private final @NotNull Process process;
	private volatile boolean frozen;

	@Override
	public @NotNull InputStream output() {
		return process.getInputStream();
	}

	@Override
	public @NotNull OutputStream input() {
		return process.getOutputStream();
	}

	@Override
	public boolean alive() {
		return process.isAlive();
	}

	@Override
	public @NotNull CompletableFuture<Void> onExit() {
		return process.onExit().thenApply(ignored -> null);
	}

	@Override
	public boolean await(@NotNull Duration timeout) throws InterruptedException {
		return process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
	}

	@Override
	public void terminate(boolean force) {
		// A stopped process would take its signal only once it runs again.
		thaw();
		if (force) {
			process.descendants().forEach(ProcessHandle::destroyForcibly);
			process.destroyForcibly();
			return;
		}

		process.descendants().forEach(ProcessHandle::destroy);
		process.destroy();
	}

	/**
	 * Stops the process and its children with {@code SIGSTOP}, which they cannot catch, so they keep their sockets but
	 * run nothing. Needs the {@code kill} command of a POSIX system.
	 */
	@Override
	public synchronized void freeze() {
		if (frozen) return;

		signal("STOP");
		frozen = true;
	}

	@Override
	public synchronized void thaw() {
		if (!frozen) return;

		signal("CONT");
		frozen = false;
	}

	@Override
	public @NotNull RunningContainer.CommandResult diagnose(@NotNull Duration timeout, @NotNull String... command) {
		List<String> call = new ArrayList<>(List.of(jcmd().toString(), Long.toString(process.pid())));
		call.addAll(List.of(command));
		try {
			// A file takes an answer of any length; a pipe nobody reads yet would block a long one.
			Path answer = Files.createTempFile("anvil-jcmd-", ".txt");
			try {
				Process jcmd = new ProcessBuilder(call).redirectErrorStream(true).redirectOutput(answer.toFile()).start();
				if (!jcmd.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
					jcmd.destroyForcibly().waitFor();
					throw new IllegalStateException("The JVM did not answer '" + String.join(" ", command) + "' within " + timeout);
				}
				return new RunningContainer.CommandResult(jcmd.exitValue(), Files.readString(answer));
			} finally {
				Files.deleteIfExists(answer);
			}
		} catch (IOException failure) {
			throw new IllegalStateException("Could not run jcmd", failure);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted waiting for jcmd", failure);
		}
	}

	/**
	 * Finds the {@code jcmd} beside the {@code java} the process runs, whose version matches it.
	 */
	private Path jcmd() {
		Path java = process.info().command().map(Path::of)
				.orElseThrow(() -> new IllegalStateException("The process is not running, or the system hides its command"));
		Path jcmd = java.resolveSibling(java.getFileName().toString().endsWith(".exe") ? "jcmd.exe" : "jcmd");
		if (!Files.isExecutable(jcmd))
			throw new UnsupportedOperationException("The Java of the process has no jcmd, which only a JDK brings: " + java);

		return jcmd;
	}

	private void signal(String signal) {
		if (System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win"))
			throw new UnsupportedOperationException("Local execution freezes a process with POSIX signals, which Windows lacks");

		List<ProcessHandle> tree = Stream.concat(Stream.of(process.toHandle()), process.descendants()).toList();
		for (ProcessHandle target : tree)
			signal(signal, target);
	}

	/**
	 * Sends a signal to one process of a tree. A tree's children come and go while it runs, so a child listed a moment
	 * ago may have exited before its signal: a process that is gone needs no signal, and only a failure for a process
	 * that is still alive is one.
	 *
	 * @param signal the signal's name without {@code SIG}, such as {@code STOP}
	 * @param target the process to send it to
	 * @throws IllegalStateException if the signal did not reach a process that is still alive
	 */
	static void signal(@NotNull String signal, @NotNull ProcessHandle target) {
		try {
			Process kill = new ProcessBuilder("kill", "-" + signal, Long.toString(target.pid())).redirectErrorStream(true).start();
			if (!kill.waitFor(SIGNAL_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
				kill.destroyForcibly();
				throw new IllegalStateException("Could not send SIG" + signal + " within " + SIGNAL_TIMEOUT);
			}
			if (kill.exitValue() != 0 && target.isAlive())
				throw new IllegalStateException("kill -" + signal + " failed: " + new String(kill.getInputStream().readAllBytes()).trim());
		} catch (IOException failure) {
			throw new IllegalStateException("Could not run kill -" + signal, failure);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted sending SIG" + signal, failure);
		}
	}
}
