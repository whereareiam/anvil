package me.whereareiam.anvil.environment.execution.managed.process.console;

import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import me.whereareiam.anvil.api.process.ProcessConsole;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Process-local console: writes commands to the process, captures its output into the workspace log and keeps the
 * output's bounded history, which {@link ConsoleHistory} holds.
 */
public final class ManagedProcessConsole implements ProcessConsole {
	private final String processName;
	private final ConsoleHistory history;
	private final Path logFile;

	private @Nullable BufferedWriter writer;
	private volatile @Nullable Thread capture;

	/**
	 * Creates the console of a process that has not launched yet.
	 *
	 * @param processName   the process's name
	 * @param workDirectory the directory on this machine that its console log is written to
	 */
	public ManagedProcessConsole(@NotNull String processName, @NotNull Path workDirectory) {
		this.processName = processName;
		this.history = new ConsoleHistory(processName);
		this.logFile = workDirectory.resolve("anvil-console.log");
	}

	/**
	 * Attaches the console to a launched process: commands go to its input, and a thread of its own captures its
	 * output until it ends.
	 *
	 * @param process          the launched process
	 * @param readinessPattern the output line that tells the process is ready, or null when none does
	 * @param onReady          runs when a line matches the readiness pattern
	 * @param onOutputEnded    runs once the output ended
	 */
	public void attach(
			@NotNull ProcessExecution process,
			@Nullable Pattern readinessPattern,
			@NotNull Runnable onReady,
			@NotNull Runnable onOutputEnded
	) {
		synchronized (this) {
			writer = new BufferedWriter(new OutputStreamWriter(process.input(), StandardCharsets.UTF_8));
		}

		Thread capture = new Thread(
				() -> capture(process, readinessPattern, onReady, onOutputEnded),
				"anvil-" + processName + "-output"
		);
		capture.setDaemon(true);
		this.capture = capture;
		capture.start();
	}

	/**
	 * Waits until the output of an exited process is captured, so that nothing is written to its
	 * workspace afterwards. Returns after the timeout when a surviving descendant keeps the output open.
	 *
	 * @param timeout maximum wait for the last output
	 */
	public void awaitOutput(@NotNull Duration timeout) {
		Thread running = capture;
		if (running == null || running == Thread.currentThread()) return;

		try {
			running.join(timeout.toMillis());
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	void append(@NotNull String text) {
		history.append(text);
	}

	/**
	 * Records a line of Anvil's own after the output was captured, in the history and in the workspace log, so
	 * retained diagnostics show what Anvil did to the process.
	 *
	 * @param text the line to record
	 */
	public void record(@NotNull String text) {
		append(text);
		try {
			Files.writeString(logFile, text + System.lineSeparator(), StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException failure) {
			append("[Anvil] Failed to record to the console log: " + failure.getMessage());
		}
	}

	/**
	 * Ends the output of a process that never launched, so watches waiting for a line stop waiting.
	 */
	public void closeOutput() {
		history.close();
	}

	@Override
	public synchronized void sendCommand(@NotNull String command) {
		BufferedWriter current = writer;
		if (current == null) throw new ProcessException(processName, "Process '" + processName + "' has no active console");

		try {
			current.write(command);
			current.newLine();
			current.flush();
		} catch (IOException failure) {
			throw new ProcessException(processName, "Could not write to process '" + processName + "'", failure);
		}
	}

	@Override
	public @NotNull List<String> tail(int maximumLines) {
		return history.tail(maximumLines);
	}

	@Override
	public @NotNull ConsoleWatch watch() {
		return history.watch();
	}

	@Override
	public @NotNull ConsoleWatch watchFromStart() {
		return history.watchFromStart();
	}

	/**
	 * Closes the process's input, so no further command reaches it.
	 */
	public synchronized void closeInput() {
		if (writer == null) return;

		try {
			writer.close();
		} catch (IOException failure) {
			append("[Anvil] Failed to close process writer: " + failure.getMessage());
		} finally {
			writer = null;
		}
	}

	/**
	 * Returns the last output as a diagnostic suffix of a failure message.
	 *
	 * @return the last output on lines of its own, or an empty text when nothing was output
	 */
	public @NotNull String diagnosticTail() {
		return history.diagnosticTail();
	}

	private void capture(ProcessExecution process, @Nullable Pattern readinessPattern, Runnable onReady, Runnable onOutputEnded) {
		try {
			// On a workbench of another machine the log's directory is the engine's own and may not exist yet.
			Files.createDirectories(logFile.getParent());
		} catch (IOException failure) {
			append("[Anvil] Failed to capture process output: " + failure.getMessage());
		}
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(process.output(), StandardCharsets.UTF_8));
		     BufferedWriter log = Files.newBufferedWriter(
				     logFile, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
			String line;
			while ((line = reader.readLine()) != null) {
				append(line);
				log.write(line);
				log.newLine();
				log.flush();

				if (readinessPattern != null && readinessPattern.matcher(line).find()) onReady.run();
			}
		} catch (IOException failure) {
			append("[Anvil] Failed to capture process output: " + failure.getMessage());
		} finally {
			closeOutput();
			onOutputEnded.run();
		}
	}
}
