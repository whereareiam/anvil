package me.whereareiam.anvil.environment.execution.local.process;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalProcessTest {
	@Test
	@DisabledOnOs(OS.WINDOWS)
	void aFrozenProcessTreeRunsNothingUntilThawedAndAGracefulStopThawsIt() throws Exception {
		Process shell = new ProcessBuilder("sh", "-c", "while true; do echo tick; sleep 0.05; done")
				.redirectErrorStream(true)
				.start();
		LocalProcess process = new LocalProcess(shell);
		AtomicInteger ticks = new AtomicInteger();
		Thread reader = Thread.ofVirtual().start(() -> {
			try (BufferedReader lines = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8))) {
				while (lines.readLine() != null) ticks.incrementAndGet();
			} catch (IOException ignored) {
				// The stream closes with the process.
			}
		});
		try {
			awaitTicks(ticks, 3);

			process.freeze();
			// A running process prints every 50 milliseconds, so the count stays the same for half a second only once
			// the process froze; the lines already on their way when it froze may arrive first.
			AtomicInteger seen = new AtomicInteger(-1);
			await("a frozen process printed").during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5))
					.until(() -> seen.getAndSet(ticks.get()) == seen.get());
			int frozen = ticks.get();

			process.thaw();
			awaitTicks(ticks, frozen + 3);

			process.freeze();
			process.terminate(false);
			assertTrue(process.await(Duration.ofSeconds(5)), "a graceful stop reaches a frozen process");
		} finally {
			shell.descendants().forEach(ProcessHandle::destroyForcibly);
			shell.destroyForcibly();
			reader.join(5000);
		}
	}

	/** A tree's children come and go, so one listed for a freeze may have exited before it is signalled. */
	@Test
	@DisabledOnOs(OS.WINDOWS)
	void aChildThatExitedBeforeItsSignalNeedsNone() throws Exception {
		Process child = new ProcessBuilder("true").start();
		assertTrue(child.waitFor(5, TimeUnit.SECONDS));

		assertDoesNotThrow(() -> LocalProcess.signal("STOP", child.toHandle()));
	}

	private static void awaitTicks(AtomicInteger ticks, int expected) {
		await("the process stopped printing").atMost(Duration.ofSeconds(5)).until(() -> ticks.get() >= expected);
	}

	@Test
	void forcedTerminationKillsAProcessTreeThatIgnoresAGracefulStop() throws Exception {
		Process shell = new ProcessBuilder("sh", "-c", "trap '' TERM; sleep 60 & echo $!; wait")
				.redirectErrorStream(true)
				.start();
		LocalProcess process = new LocalProcess(shell);
		try {
			long child = Long.parseLong(new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8)).readLine());
			ProcessHandle descendant = ProcessHandle.of(child).orElseThrow();

			process.terminate(false);
			assertFalse(process.await(Duration.ofMillis(300)), "the shell ignores a graceful stop");

			process.terminate(true);

			assertTrue(process.await(Duration.ofSeconds(5)));
			descendant.onExit().get(5, TimeUnit.SECONDS);
			assertFalse(descendant.isAlive());
		} finally {
			shell.descendants().forEach(ProcessHandle::destroyForcibly);
			shell.destroyForcibly();
		}
	}
}
