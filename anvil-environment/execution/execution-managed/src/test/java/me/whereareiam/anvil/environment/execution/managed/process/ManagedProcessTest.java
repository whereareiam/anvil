package me.whereareiam.anvil.environment.execution.managed.process;

import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.environment.execution.local.process.LocalProcess;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import me.whereareiam.anvil.environment.execution.managed.process.type.ManagedContainer;
import me.whereareiam.anvil.environment.execution.managed.process.type.ManagedServer;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagedProcessTest {
	@TempDir
	Path temporary;

	@Test
	void supervisesAndStopsAReadyProcess() {
		ManagedServer process = process("ready");
		start(process,
				List.of("sh", "-c", "echo READY; while read line; do [ \"$line\" = stop ] && exit 0; done"),
				Map.of(),
				Duration.ofSeconds(3)
		);

		assertEquals(ProcessState.READY, process.state());
		process.stop(Duration.ofSeconds(3));
		assertEquals(ProcessState.STOPPED, process.state());
		assertFalse(process.failed());
		assertTrue(process.console().tail(10).contains("READY"));
	}

	@Test
	void reportsReadinessTimeoutAndAllowsOwnerCleanup() {
		ManagedServer process = process("timeout");
		try {
			ProcessException failure = assertThrows(ProcessException.class, () -> start(process,
					List.of("sh", "-c", "while read line; do [ \"$line\" = stop ] && exit 0; done"),
					Map.of(), Duration.ofMillis(100)
			));
			assertEquals("timeout", failure.processName());
			assertEquals(ProcessState.FAILED, process.state());
		} finally {
			process.stop(Duration.ofSeconds(1));
		}
		assertEquals(ProcessState.STOPPED, process.state());
	}

	@Test
	void aJvmThatDoesNotBecomeReadyLeavesItsThreadsInTheConsoleLog() throws Exception {
		ManagedServer process = process("hanging", true);
		try {
			ProcessException failure = assertThrows(ProcessException.class,
					() -> start(process, HangingProgram.command("starting"), Map.of(), Duration.ofSeconds(5)));

			assertTrue(failure.getMessage().endsWith("starting"), failure.getMessage());
			assertEquals(0, failure.getSuppressed().length);
			assertThreadsLogged(process, "[Anvil] Process 'hanging' did not become ready in time; its threads:");
		} finally {
			process.kill(Duration.ofSeconds(10));
		}
	}

	@Test
	void aJvmThatDoesNotStopLeavesItsThreadsInTheConsoleLog() throws Exception {
		ManagedServer process = process("lingering", true);
		start(process, HangingProgram.command("READY"), Map.of(), Duration.ofSeconds(20));

		assertThrows(ProcessException.class, () -> process.stop(Duration.ofSeconds(1)));

		assertEquals(ProcessState.STOPPED, process.state());
		assertThreadsLogged(process, "[Anvil] Process 'lingering' did not stop in time; its threads:");
	}

	@Test
	void dumpsTheThreadsAndTheHeapOfARunningJvmOnRequest() throws Exception {
		ManagedServer process = process("dumped", true);
		start(process, HangingProgram.command("READY"), Map.of(), Duration.ofSeconds(20));
		try {
			String threads = process.dump(DumpKind.THREADS);
			assertTrue(process.files().read(threads).contains("HangingProgram.main"));

			String heap = process.dump(DumpKind.HEAP);
			assertTrue(new String(process.files().readBytes(heap), 0, 12, StandardCharsets.US_ASCII).startsWith("JAVA PROFILE"));
			assertTrue(process.console().tail(1).getFirst().endsWith("was written to " + heap), process.console().tail(1)::getFirst);
			assertEquals(ProcessState.READY, process.state());

			process.freeze();
			assertThrows(IllegalStateException.class, () -> process.dump(DumpKind.THREADS));
		} finally {
			process.kill(Duration.ofSeconds(10));
		}
		assertThrows(IllegalStateException.class, () -> process.dump(DumpKind.THREADS));
	}

	/** Neither program is a JVM, but only the first is said to be one, as a server on a Java without jcmd is. */
	@Test
	void aDumpThatFailsStaysBesideTheTimeoutAndAProcessThatIsNoJvmIsNotAsked() {
		for (boolean jvm : List.of(true, false)) {
			ManagedServer process = process("undumpable-" + jvm, jvm);
			Class<? extends RuntimeException> refusal = jvm ? IllegalStateException.class : UnsupportedOperationException.class;
			try {
				ProcessException failure = assertThrows(ProcessException.class,
						() -> start(process, List.of("sh", "-c", "exec sleep 60"), Map.of(), Duration.ofMillis(100)));

				assertTrue(failure.getMessage().contains("did not become ready within PT0.1S"), failure.getMessage());
				assertEquals(jvm ? 1 : 0, failure.getSuppressed().length);
				assertThrows(refusal, () -> process.dump(DumpKind.THREADS));
			} finally {
				process.kill(Duration.ofSeconds(10));
			}
		}
	}

	private static void assertThreadsLogged(ManagedServer process, String heading) throws IOException {
		List<String> log = Files.readAllLines(process.consoleDirectory().resolve("anvil-console.log"));
		assertTrue(log.contains(heading), () -> String.join("\n", log));
		assertTrue(log.subList(log.indexOf(heading), log.size()).stream().anyMatch(line -> line.contains("HangingProgram.main")),
				() -> String.join("\n", log));
	}

	@Test
	void marksProcessFailedWhenExecutionCannotBeCreated() {
		ManagedServer process = process("launch-failure");
		assertThrows(UncheckedIOException.class, () -> process.start(
				() -> { throw new UncheckedIOException(new IOException("launch failed")); },
				Duration.ofSeconds(1)
		));
		assertEquals(ProcessState.FAILED, process.state());
	}

	@Test
	void reportsExitBeforeReadinessWithoutWaitingForTheDeadline() {
		ManagedServer process = process("early-exit");
		try {
			assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThrows(ProcessException.class, () -> start(process,
					List.of("sh", "-c", "echo FAILED; exit 7"), Map.of(), Duration.ofSeconds(30)
			)));
			assertEquals(ProcessState.FAILED, process.state());
		} finally {
			process.stop(Duration.ofSeconds(1));
		}
	}

	@Test
	void reportsCaptureFailureWithoutWaitingForReadinessTimeout() throws Exception {
		ManagedServer process = process("capture-failure");
		Files.createDirectories(process.consoleDirectory().resolve("anvil-console.log"));
		try {
			assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThrows(ProcessException.class, () -> start(process,
					List.of("sh", "-c", "exec sleep 30"), Map.of(), Duration.ofSeconds(30)
			)));
			assertTrue(process.console().tail(10).stream().anyMatch(line -> line.contains("Failed to capture process output")));
		} finally {
			process.stop(Duration.ofMillis(100));
		}
	}

	@Test
	void escalatesWhenTheProcessIgnoresStopAndTerminationAndFailsIt() {
		ManagedServer process = process("stubborn");
		start(process,
				List.of("sh", "-c", "trap '' TERM; echo READY; while :; do sleep 0.1; done"),
				Map.of(), Duration.ofSeconds(3)
		);
		try {
			ProcessException failure = assertTimeoutPreemptively(Duration.ofSeconds(5),
					() -> assertThrows(ProcessException.class, () -> process.stop(Duration.ofMillis(50))));
			assertEquals("Process 'stubborn' did not stop within PT0.05S of its stop command and was killed",
					failure.getMessage());
			assertEquals(ProcessState.STOPPED, process.state());
			assertTrue(process.failed());
			assertThrows(ProcessException.class, () -> process.console().sendCommand("after-stop"));
			process.stop(Duration.ofMillis(50));
		} finally {
			process.stop(Duration.ofMillis(50));
		}
	}

	@Test
	void failsAProcessThatOnlyEndsWhenItIsTerminatedAfterItsStopCommand() {
		ManagedServer process = process("hanging-shutdown");
		start(process,
				List.of("sh", "-c", "echo READY; while read line; do [ \"$line\" = stop ] && exec sleep 60; done"),
				Map.of(), Duration.ofSeconds(3)
		);

		ProcessException failure = assertTimeoutPreemptively(Duration.ofSeconds(5),
				() -> assertThrows(ProcessException.class, () -> process.stop(Duration.ofMillis(200))));
		assertEquals("Process 'hanging-shutdown' did not stop within PT0.2S of its stop command and was terminated",
				failure.getMessage());
		assertEquals(ProcessState.STOPPED, process.state());
		assertTrue(process.failed());
		assertTrue(process.console().tail(10).contains("READY"));
	}

	@Test
	void killsAProcessWithoutItsShutdownSequenceAndWithoutFailingIt() throws Exception {
		ManagedServer process = process("killed");
		start(process,
				List.of("sh", "-c", "trap 'echo CLEAN; exit 0' TERM; echo READY; "
						+ "while read line; do [ \"$line\" = stop ] && echo CLEAN && exit 0; done"),
				Map.of(), Duration.ofSeconds(3)
		);

		assertTimeoutPreemptively(Duration.ofSeconds(3), () -> process.kill(Duration.ofSeconds(10)));

		assertEquals(ProcessState.STOPPED, process.state());
		assertFalse(process.failed());
		String marker = "[Anvil] Process 'killed' was killed on request without a clean shutdown";
		assertEquals(List.of("READY", marker), process.console().tail(10));
		assertEquals(List.of("READY", marker), Files.readAllLines(process.consoleDirectory().resolve("anvil-console.log")));
		assertThrows(ProcessException.class, () -> process.console().sendCommand("after-kill"));
	}

	@Test
	void killingAProcessThatAlreadyExitedStillReportsTheCrash() throws Exception {
		ManagedServer process = process("crashed");
		start(process, List.of("sh", "-c", "echo READY; sleep 0.2; exit 3"), Map.of(), Duration.ofSeconds(3));
		await("the crash").atMost(Duration.ofSeconds(3)).until(() -> process.state() == ProcessState.FAILED);

		process.kill(Duration.ofSeconds(1));

		assertEquals(ProcessState.STOPPED, process.state());
		assertTrue(process.failed());
		assertFalse(process.console().tail(10).stream().anyMatch(line -> line.contains("killed on request")));
	}

	@Test
	void boundsHistoryWhilePersistingAllOutputAndKeepsSnapshotsImmutable() throws Exception {
		ManagedServer process = process("history");
		start(process,
				List.of("sh", "-c", "i=0; while [ $i -lt 2100 ]; do echo line-$i; i=$((i + 1)); done; echo READY; "
						+ "while read line; do [ \"$line\" = stop ] && exit 0; done"),
				Map.of(), Duration.ofSeconds(3)
		);
		try {
			var snapshot = process.console().tail(3000);
			assertEquals(2000, snapshot.size());
			assertFalse(snapshot.contains("line-0"));
			assertTrue(Files.readString(process.consoleDirectory().resolve("anvil-console.log")).contains("line-0"));
			assertThrows(UnsupportedOperationException.class, snapshot::clear);
			assertTrue(process.console().tail(0).isEmpty());
			assertThrows(IllegalArgumentException.class, () -> process.console().tail(-1));
			assertThrows(IllegalStateException.class, () -> start(process,
					List.of("sh"), Map.of(), Duration.ofSeconds(1)));
		} finally {
			process.stop(Duration.ofSeconds(1));
		}
	}

	private void start(ManagedServer process, List<String> command, Map<String, String> environment, Duration timeout) {
		process.start(() -> {
			try {
				Files.createDirectories(process.consoleDirectory());
				ProcessBuilder builder = new ProcessBuilder(command)
						.directory(process.consoleDirectory().toFile())
						.redirectErrorStream(true);

				builder.environment().putAll(environment);

				return new LocalProcess(builder.start());
			} catch (IOException failure) {
				throw new UncheckedIOException(failure);
			}
		}, timeout);
	}

	private ManagedServer process(String name) {
		return process(name, false);
	}

	private ManagedServer process(String name, boolean jvm) {
		return new ManagedServer(ManagedProcessIdentity.builder()
				.name(name)
				.address(new InetSocketAddress("127.0.0.1", 25565))
				.consoleDirectory(temporary.resolve(name))
				.files(new WorkspaceProcessFiles(temporary.resolve(name), new WorkspaceFiles()))
				.jvm(jvm)
				.readinessPattern(Pattern.compile("READY"))
				.stopCommand("stop")
				.build());
	}

	@Test
	void aProcessWithoutAReadinessLineIsReadyOnceItsPortsListenAndStopsWithoutAStopCommand() throws IOException {
		try (ServerSocket listener = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
			InetSocketAddress port = new InetSocketAddress("127.0.0.1", listener.getLocalPort());
			Thread.ofVirtual().start(() -> {
				while (!listener.isClosed()) {
					try (var accepted = listener.accept()) {
						accepted.getInputStream().transferTo(OutputStream.nullOutputStream());
					} catch (IOException ignored) {
						return;
					}
				}
			});
			ManagedContainer container = new ManagedContainer(ManagedProcessIdentity.builder()
					.name("probed")
					.address(port)
					.listener(Integer.toString(port.getPort()), port)
					.consoleDirectory(temporary.resolve("probed"))
					.files(new WorkspaceProcessFiles(temporary.resolve("probed"), new WorkspaceFiles()))
					.build());
			container.start(() -> new LocalProcess(launch(List.of("sh", "-c", "exec sleep 60"))), Duration.ofSeconds(5));
			try {
				assertEquals(ProcessState.READY, container.state());
				assertEquals(port, container.port(port.getPort()));
				assertThrows(IllegalArgumentException.class, () -> container.port(1));
			} finally {
				container.stop(Duration.ofSeconds(5));
			}

			assertEquals(ProcessState.STOPPED, container.state());
			assertFalse(container.failed());
		}
	}

	private Process launch(List<String> command) {
		try {
			Files.createDirectories(temporary.resolve("probed"));
			return new ProcessBuilder(command).directory(temporary.resolve("probed").toFile()).redirectErrorStream(true).start();
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}

	@Test
	void terminatesTheProcessEvenWhenItsConsoleIsClosed() {
		ManagedServer process = process("closed-console");
		start(process,
				List.of("sh", "-c", "exec 0<&-; echo READY; exec sleep 60"),
				Map.of(), Duration.ofSeconds(3)
		);

		try {
			assertThrows(ProcessException.class,
					() -> process.stop(Duration.ofMillis(100)));
			assertEquals(ProcessState.STOPPED, process.state());
		} finally {
			process.stop(Duration.ofMillis(100));
		}
	}

	@Test
	void consoleWatchExcludesOldLinesAndWaitsForNewOutput() {
		ManagedServer process = echoProcess("cursor");

		try {
			assertEquals("READY", process.console().watchFromStart().printed("READY", Duration.ofSeconds(1)));
			ConsoleWatch output = process.console().watch();
			assertThrows(ProcessException.class, () -> output.printed("READY", Duration.ofMillis(50)));
			process.console().sendCommand("READY");
			assertEquals("READY", output.printed("READY", Duration.ofSeconds(1)));
			assertThrows(IllegalArgumentException.class, () -> output.printed("x", Duration.ZERO));
		} finally {
			process.stop(Duration.ofSeconds(1));
		}
	}

	@Test
	void consoleWaitReportsClosedOutputAndPreservesInterruption() {
		ManagedServer process = echoProcess("closed-output");
		try {
			Thread.currentThread().interrupt();
			assertThrows(
				ProcessException.class,
				() -> process.console().watch().printed("missing", Duration.ofSeconds(1)));
			assertTrue(Thread.currentThread().isInterrupted());
		} finally {
			Thread.interrupted();
			process.stop(Duration.ofSeconds(1));
		}

		assertTrue(assertThrows(
					ProcessException.class,
					() -> process.console().watch().printed("missing", Duration.ofSeconds(10)))
					.getMessage()
					.contains("no further console output"));
	}

	@Test
	void consoleWaitRejectsEvictedHistory() {
		ManagedServer process = process("overflow");
		start(process, List.of("sh", "-c",
							"echo READY; read line; i=0; while [ $i -lt 2500 ]; do echo LINE; i=$((i+1)); done; " +
							"echo END; read line"),
					Map.of(), Duration.ofSeconds(3));

		try {
			ConsoleWatch output = process.console().watch();
			process.console().sendCommand("flood");
			assertTrue(
				assertThrows(ProcessException.class, () -> output.printed("END", Duration.ofSeconds(3)))
					.getMessage()
					.contains("evicted"));
		} finally {
			process.stop(Duration.ofSeconds(1));
		}
	}

	private ManagedServer echoProcess(String name) {
		ManagedServer process = process(name);
		start(
				process,
				List.of("sh", "-c", "echo READY; while read line; do [ \"$line\" = stop ] && exit 0; echo \"$line\"; done"),
				Map.of(), Duration.ofSeconds(3)
		);

		return process;
	}

	/** A server that prints one line and then hangs: it ignores every command until its input closes. */
	static final class HangingProgram {
		static List<String> command(String line) {
			return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
					"-cp", System.getProperty("java.class.path"), HangingProgram.class.getName(), line);
		}

		public static void main(String[] args) throws IOException {
			System.out.println(args[0]);
			System.in.transferTo(OutputStream.nullOutputStream());
		}
	}
}
