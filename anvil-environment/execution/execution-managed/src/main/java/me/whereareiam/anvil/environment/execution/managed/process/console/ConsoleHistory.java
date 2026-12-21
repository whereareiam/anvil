package me.whereareiam.anvil.environment.execution.managed.process.console;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.model.process.console.ConsoleLine;
import me.whereareiam.anvil.api.model.process.console.ConsoleOutput;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * The bounded history of one process's console lines and the watches that wait for and read them.
 */
@RequiredArgsConstructor
final class ConsoleHistory {
	private static final int HISTORY_LIMIT = 2000;

	private final @NotNull String processName;
	private final Deque<Line> lines = new ArrayDeque<>();
	private long sequence;
	private boolean closed;

	void append(@NotNull String text) {
		synchronized (lines) {
			lines.addLast(new Line(++sequence, text));

			while (lines.size() > HISTORY_LIMIT)
				lines.removeFirst();

			lines.notifyAll();
		}
	}

	/**
	 * Ends the history: no further line arrives, and watches waiting for one stop waiting.
	 */
	void close() {
		synchronized (lines) {
			closed = true;
			lines.notifyAll();
		}
	}

	@NotNull List<String> tail(int maximumLines) {
		if (maximumLines < 0) throw new IllegalArgumentException("maximumLines must not be negative");

		synchronized (lines) {
			List<String> copy = lines.stream()
					.map(Line::text)
					.toList();
			int from = Math.max(0, copy.size() - maximumLines);

			return List.copyOf(copy.subList(from, copy.size()));
		}
	}

	/**
	 * Returns the last lines of the history as a diagnostic suffix of a failure message.
	 *
	 * @return the last output on lines of its own, or an empty text when nothing was output
	 */
	@NotNull String diagnosticTail() {
		List<String> tail = tail(30);
		return tail.isEmpty() ? "" : "\nLast output:\n" + String.join("\n", tail);
	}

	@NotNull ConsoleWatch watch() {
		synchronized (lines) {
			return new Watch(sequence);
		}
	}

	@NotNull ConsoleWatch watchFromStart() {
		synchronized (lines) {
			return new Watch(lines.isEmpty() ? sequence : lines.getFirst().sequence() - 1);
		}
	}

	private @Nullable Line next(long after, Predicate<String> matcher) {
		for (Line line : lines)
			if (line.sequence() > after && matcher.test(line.text())) return line;

		return null;
	}

	private boolean evicted(long after) {
		return !lines.isEmpty() && after < lines.getFirst().sequence() - 1;
	}

	private void waitForOutput(long remaining) {
		try {
			TimeUnit.NANOSECONDS.timedWait(lines, remaining);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProcessException(
					processName,
					"Interrupted while waiting for console output from '" + processName + "'",
					failure
			);
		}
	}

	private ProcessException failure(String message) {
		return new ProcessException(processName, message + diagnosticTail());
	}

	/**
	 * A position in this history that each wait or read moves forward.
	 */
	@AllArgsConstructor(access = AccessLevel.PRIVATE)
	private final class Watch implements ConsoleWatch {
		private long position;

		@Override
		public @NotNull String printed(@NotNull Predicate<String> matcher, @NotNull Duration timeout) {
			if (timeout.isNegative() || timeout.isZero()) throw new IllegalArgumentException("timeout must be positive");

			long deadline = System.nanoTime() + timeout.toNanos();
			synchronized (lines) {
				while (true) {
					if (evicted(position)) throw failure("Console history after line " + position + " was evicted");

					Line line = next(position, matcher);
					if (line != null) {
						position = line.sequence();
						return line.text();
					}

					if (closed) throw failure("Process has no further console output while waiting for a matching line");

					long remaining = deadline - System.nanoTime();
					if (remaining <= 0) throw failure("Process did not output a matching line within " + timeout);

					waitForOutput(remaining);
				}
			}
		}

		@Override
		public void neverPrinted(@NotNull Predicate<String> matcher, @NotNull Duration duration) {
			long deadline = System.nanoTime() + duration.toNanos();
			synchronized (lines) {
				while (true) {
					Line line = next(position, matcher);
					if (line != null) throw failure("Process output a line it must not output: " + line.text());

					long remaining = deadline - System.nanoTime();
					if (closed || remaining <= 0) return;

					waitForOutput(remaining);
				}
			}
		}

		@Override
		public @NotNull ConsoleOutput read(int maximumLines) {
			if (maximumLines <= 0) throw new IllegalArgumentException("maximumLines must be positive");

			synchronized (lines) {
				boolean truncated = evicted(position);
				List<ConsoleLine> batch = lines.stream()
						.filter(line -> line.sequence() > position)
						.limit(maximumLines)
						.map(line -> new ConsoleLine(line.sequence(), line.text()))
						.toList();
				if (!batch.isEmpty()) position = batch.getLast().sequence();

				return new ConsoleOutput(truncated, closed, batch);
			}
		}
	}

	private record Line(long sequence, String text) { }
}
