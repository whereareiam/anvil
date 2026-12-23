package me.whereareiam.anvil.workbench.local;

import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.network.model.NetworkPolicy;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessScheduling;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.JavaMainLaunch;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalWorkbenchTest {
	@TempDir
	Path temporary;

	@Test
	void reportsTheMachinesCapacityEveryHostAndUnavailableExecutionProviders() {
		try (var workbench = new LocalWorkbench(options(), Map.of("ready", provider("ready", null),
				"stopped", provider("stopped", "the daemon does not answer")))) {
			WorkbenchFacts facts = workbench.facts();

			assertEquals("local", facts.workbenchName());
			assertTrue(facts.processors() >= 1);
			assertTrue(facts.memoryMegabytes() > 0);
			assertEquals(Set.of("ready", "stopped"), facts.executions());
			assertEquals(Map.of("stopped", "the daemon does not answer"), facts.unavailableExecutions());
			assertEquals(List.of("*"), facts.reachableHosts());
		}
	}

	@Test
	void opensSessionsWithItsOwnServicesAndTheScenariosContext() {
		ExecutionContext context = ExecutionContext.builder()
				.networkPolicy(NetworkPolicy.builder().bindAddress("127.0.0.2").build()).build();
		var provider = new RecordingProvider();

		try (var workbench = new LocalWorkbench(options(), Map.of("recording", provider))) {
			workbench.executions().get("recording").open(context);
			workbench.executions().get("recording").open(context);

			assertSame(context, provider.contexts.getFirst());
			assertEquals(temporary.resolve("cache"), provider.services.getFirst().cacheDirectory());
			assertSame(provider.services.get(0).ports(), provider.services.get(1).ports(), "One workbench reserves ports once");
		}
	}

	@Test
	void opensTheSessionsOfEachEngineUnderItsOwnDownloadPolicyOnOneMachine() {
		ExecutionContext context = ExecutionContext.builder().build();
		var provider = new RecordingProvider();

		try (var workbench = new LocalWorkbench(options().toBuilder().refresh(true).build(), Map.of("recording", provider))) {
			workbench.executions().get("recording").open(context);
			workbench.under(DownloadPolicy.builder().offline(true).build()).executions().get("recording").open(context);
			ExecutionServices own = provider.services.get(0);
			ExecutionServices other = provider.services.get(1);

			assertTrue(own.refresh() && !own.offline(), "The workbench itself follows the options it was opened with");
			assertTrue(other.offline() && !other.refresh(), "The other engine's sessions follow its own policy");
			assertSame(own.ports(), other.ports(), "Engines on one machine must not receive the same port");
			assertEquals(own.cacheDirectory(), other.cacheDirectory());
		}
	}

	@Test
	void keepsDownloadingAfterAnotherEngineLeft() throws IOException {
		HttpServer vendor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		vendor.createContext("/", exchange -> {
			byte[] content = exchange.getRequestURI().getPath().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, content.length);
			exchange.getResponseBody().write(content);
			exchange.close();
		});
		vendor.start();
		URI address = URI.create("http://127.0.0.1:" + vendor.getAddress().getPort());

		try (var workbench = new LocalWorkbench(options(), Map.of())) {
			try (Workbench other = workbench.under(DownloadPolicy.builder().build())) {
				assertEquals("/first", other.artifacts().read(address.resolve("/first")));
			}

			assertEquals("/second", workbench.artifacts().read(address.resolve("/second")));
		} finally {
			vendor.stop(0);
		}
	}

	@Test
	void refusesToStayOfflineAndRefreshAtOnce() {
		EngineOptions both = options().toBuilder().offline(true).refresh(true).build();

		assertThrows(IllegalArgumentException.class, () -> new LocalWorkbench(both, Map.of()));
	}

	@Test
	void refusesToLaunchAJvmThatNeedsANewerJavaThanItsOwn() {
		int current = Runtime.version().feature();
		var launch = JavaMainLaunch.builder().mainClass("example.Worker").javaVersion(current + 4).build();

		try (var workbench = new LocalWorkbench(options(), Map.of())) {
			IllegalStateException failure = assertThrows(IllegalStateException.class, () -> workbench.launch(launch));
			assertEquals("example.Worker requires Java " + (current + 4) + ", but the local workbench runs Java " + current,
					failure.getMessage());
		}
	}

	@Test
	void launchesAWorkerWithAnOrderedClasspathLongerThanTheWindowsCommandLineLimit() throws Exception {
		List<Path> entries = new ArrayList<>();
		for (int index = 0; index < 512; index++)
			entries.add(temporary.resolve("player's test #1").resolve("protocol-dependencies/netty\\transport-" + index + ".jar"));
		if (File.separatorChar == '/') entries.add(temporary.resolve("a\"b\nc\rd\te\ff"));
		entries.add(Path.of(ClasspathWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI()));

		String expected = String.join(File.pathSeparator, entries.stream().map(Path::toString).toList());
		assertTrue(expected.length() > 32_767);

		Path report = temporary.resolve("class path.txt");
		var launch = JavaMainLaunch.builder()
				.classpath(entries)
				.jvmArgument("-Dworker.name=Test player")
				.mainClass(ClasspathWorker.class.getName())
				.argument(report.toString())
				.build();
		var options = options().toBuilder().workDirectory(temporary.resolve("work #1")).build();
		try (var workbench = new LocalWorkbench(options, Map.of())) {
			Process worker = workbench.launch(launch);
			try {
				assertEquals(1, workFiles(workbench).size());
				worker.getOutputStream().close();
				assertTrue(worker.waitFor(10, TimeUnit.SECONDS));
				assertEquals(0, worker.exitValue(), () -> worker.errorReader().lines().collect(Collectors.joining("\n")));
				assertEquals("Test player", worker.inputReader().readLine());
				assertEquals(expected, Files.readString(report));
			} finally {
				if (worker.isAlive()) worker.destroyForcibly().waitFor();
			}
			await().until(() -> workFiles(workbench).isEmpty());
		}
	}

	@Test
	void removesTheClasspathFileWhenTheWorkerCannotStart() throws IOException {
		var launch = JavaMainLaunch.builder().mainClass("example.Worker").argument("invalid\0argument").build();
		try (var workbench = new LocalWorkbench(options(), Map.of())) {
			assertThrows(IOException.class, () -> workbench.launch(launch));
			assertTrue(workFiles(workbench).isEmpty());
		}
	}

	private static List<Path> workFiles(LocalWorkbench workbench) throws IOException {
		try (var files = Files.list(workbench.workDirectory())) {
			return files.toList();
		}
	}

	/**
	 * Stays alive until its caller closes stdin, then reports what the Java launcher supplied.
	 */
	public static class ClasspathWorker {
		public static void main(String[] args) throws IOException {
			System.in.read();
			Files.writeString(Path.of(args[0]), System.getProperty("java.class.path"));
			System.out.println(System.getProperty("worker.name"));
		}
	}

	@Test
	void keepsTheEnginesFilesWhereTheyAre() {
		try (var workbench = new LocalWorkbench(options(), Map.of())) {
			assertEquals(temporary.resolve("plugin.jar"), workbench.store(temporary.resolve("build/../plugin.jar")));
			assertEquals(temporary.resolve("work"), workbench.workDirectory());
			assertEquals(temporary.resolve("cache"), workbench.cacheDirectory());
		}
	}

	/**
	 * Options as the engine resolves them, which leaves no scheduling member open.
	 */
	private EngineOptions options() {
		return EngineOptions.builder()
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(temporary.resolve("work"))
				.downloadParallelism(1)
				.processScheduling(ProcessScheduling.builder().priority(ProcessPriority.NORMAL).build())
				.build();
	}

	/**
	 * Opens sessions that prepare nothing, and keeps what each was opened with.
	 */
	private static final class RecordingProvider implements ExecutionProvider {
		private final List<ExecutionContext> contexts = new ArrayList<>();
		private final List<ExecutionServices> services = new ArrayList<>();

		public @NotNull String id() { return "recording"; }
		public boolean preservesClientAddress() { return true; }
		public boolean connectsEnvironments() { return true; }
		public @Nullable String unavailableReason() { return null; }
		public @NotNull ExecutionSession open(@NotNull ExecutionContext opened, @NotNull ExecutionServices with) {
			contexts.add(opened);
			services.add(with);
			return new ExecutionSession() {
				public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
					throw new AssertionError("No process is prepared");
				}
				public void close() { }
			};
		}
	}

	private static ExecutionProvider provider(String id, @Nullable String unavailable) {
		return new ExecutionProvider() {
			public @NotNull String id() { return id; }
			public boolean preservesClientAddress() { return true; }
			public boolean connectsEnvironments() { return true; }
			public @Nullable String unavailableReason() { return unavailable; }
			public @NotNull ExecutionSession open(@NotNull ExecutionContext context, @NotNull ExecutionServices services) {
				throw new AssertionError("No session is opened");
			}
		};
	}
}
