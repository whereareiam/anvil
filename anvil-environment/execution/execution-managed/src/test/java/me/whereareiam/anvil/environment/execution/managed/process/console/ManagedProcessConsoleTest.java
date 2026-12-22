package me.whereareiam.anvil.environment.execution.managed.process.console;

import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import me.whereareiam.anvil.api.process.console.model.ConsoleLine;
import me.whereareiam.anvil.api.process.console.model.ConsoleOutput;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagedProcessConsoleTest {
	@TempDir Path directory;

	@Test
	void readsThroughIndependentWatchesWithoutDuplicatesAndReportsEvictedHistory() {
		ManagedProcessConsole console = new ManagedProcessConsole("server", directory);
		console.append("first");
		console.append("second");
		ConsoleWatch firstReader = console.watchFromStart();
		ConsoleWatch secondReader = console.watchFromStart();

		assertEquals(List.of("first"), firstReader.read(1).lines().stream().map(ConsoleLine::text).toList());
		assertEquals(2, secondReader.read(10).lines().size());
		assertEquals("second", firstReader.read(1).lines().getFirst().text());
		assertTrue(firstReader.read(1).lines().isEmpty());
		assertTrue(console.watch().read(1).lines().isEmpty());

		for (int index = 0; index < 2100; index++) console.append("extra " + index);
		ConsoleOutput evicted = firstReader.read(1);
		assertTrue(evicted.truncated());
		assertEquals(103, evicted.lines().getFirst().sequence());
		assertFalse(firstReader.read(1).truncated());
		assertEquals(103, console.watchFromStart().read(1).lines().getFirst().sequence());
		assertThrows(IllegalArgumentException.class, () -> firstReader.read(0));
	}

	@Test
	void waitsForEachNextPrintedLineAndRefusesAForbiddenOne() {
		ManagedProcessConsole console = new ManagedProcessConsole("server", directory);
		console.append("Done (1.2s)");
		ConsoleWatch output = console.watch();
		Duration wait = Duration.ofMillis(50);

		assertThrows(ProcessException.class, () -> output.printed("Done", wait));
		output.neverPrinted("Done", wait);

		console.append("Alice joined the game");
		console.append("Alice joined the game");
		assertEquals("Alice joined the game", output.printed("joined", wait));
		assertEquals("Alice joined the game", output.printed("joined", wait));
		assertThrows(ProcessException.class, () -> output.printed("joined", wait));

		console.append("Exception in thread");
		ProcessException forbidden = assertThrows(ProcessException.class, () -> output.neverPrinted("Exception", wait));
		assertTrue(forbidden.getMessage().contains("Exception in thread"), forbidden.getMessage());
		assertThrows(IllegalArgumentException.class, () -> output.printed("", wait));

		console.append("[12:00:01] Bob left the game");
		assertEquals("[12:00:01] Bob left the game", output.printed(line -> line.endsWith("left the game"), wait));
		output.neverPrinted(line -> line.endsWith("left the game"), wait);
	}

	@Test
	void awaitingTheOutputOfAnExitedProcessLeavesNothingToBeWrittenToItsWorkspaceLater() throws Exception {
		ManagedProcessConsole console = new ManagedProcessConsole("server", directory);
		PipedOutputStream output = new PipedOutputStream();
		PipedInputStream captured = new PipedInputStream(output);
		console.attach(new Exited(captured), Pattern.compile("READY"), () -> { }, () -> { });

		// The last line arrives after the process is gone, as it does when the capture thread is scheduled late: only
		// once the test waits for the output.
		Thread waiting = Thread.currentThread();
		Thread late = new Thread(() -> {
			try {
				await("the test awaits the output").atMost(Duration.ofSeconds(10))
						.until(() -> waiting.getState() == Thread.State.TIMED_WAITING);
				output.write("last words\n".getBytes(StandardCharsets.UTF_8));
				output.close();
			} catch (IOException failure) {
				throw new IllegalStateException(failure);
			}
		});
		late.start();

		console.awaitOutput(Duration.ofSeconds(10));

		assertEquals(List.of("last words"), Files.readAllLines(directory.resolve("anvil-console.log")));
		late.join();
	}

	@Test
	void stopsAwaitingOutputThatASurvivingDescendantKeepsOpen() throws Exception {
		ManagedProcessConsole console = new ManagedProcessConsole("server", directory);
		PipedOutputStream held = new PipedOutputStream();
		console.attach(new Exited(new PipedInputStream(held)), Pattern.compile("READY"), () -> { }, () -> { });

		long started = System.nanoTime();
		console.awaitOutput(Duration.ofMillis(200));

		assertTrue(Duration.ofNanos(System.nanoTime() - started).compareTo(Duration.ofSeconds(5)) < 0);
		held.close();
	}

	/**
	 * A process that has exited and whose output is read from the given stream.
	 */
	private record Exited(InputStream output) implements ProcessExecution {
		@Override
		public @NotNull OutputStream input() { return OutputStream.nullOutputStream(); }

		@Override
		public boolean alive() { return false; }

		@Override
		public @NotNull CompletableFuture<Void> onExit() { return CompletableFuture.completedFuture(null); }

		@Override
		public boolean await(@NotNull Duration timeout) { return true; }

		@Override
		public void terminate(boolean force) { }
	}
}
