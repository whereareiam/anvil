package me.whereareiam.anvil.workbench.server;

import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.AssetRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.remote.RemoteWorkbench;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@Tag("integration")
class WorkbenchServerIntegrationTest {
	private static final DownloadPolicy DOWNLOADS = DownloadPolicy.builder().build();

	@TempDir
	Path temporary;

	private WorkbenchServer server;
	private Pairing pairing;

	@BeforeEach
	void startWorkbench() throws Exception {
		ServerSettings settings = ServerSettings.read(temporary.resolve("workbench")).toBuilder()
				.name("bench").bindAddress("127.0.0.1").port(0).clearExecutions().execution(ServerSettings.LOCAL).build();
		server = new WorkbenchServer(settings);
		server.start();
		String code = server.newPairingCode();
		pairing = WorkbenchConnection.pair("bench", "127.0.0.1:" + server.port(), code, "test-engine");
	}

	@AfterEach
	void stopWorkbench() throws IOException {
		server.close();
	}

	@Test
	void pairsOnceAndPinsTheWorkbenchsCertificate() throws Exception {
		assertEquals(server.fingerprint(), pairing.fingerprint());
		assertThrows(IOException.class, () -> WorkbenchConnection.pair("bench", "127.0.0.1:" + server.port(), "WRONGCODE00", "intruder"));

		Pairing forged = pairing.toBuilder().fingerprint("0".repeat(64)).build();
		assertThrows(WorkbenchException.class, () -> RemoteWorkbench.connect(forged, DOWNLOADS));
		Pairing stolen = pairing.toBuilder().token("f".repeat(64)).build();
		assertThrows(WorkbenchException.class, () -> RemoteWorkbench.connect(stolen, DOWNLOADS));
	}

	@Test
	void reportsItsFactsAndRootsAndStoresEngineFilesOnce() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			WorkbenchFacts facts = workbench.facts();
			assertEquals("bench", facts.workbenchName());
			assertTrue(facts.executions().contains("local"));
			assertEquals(temporary.resolve("workbench/work"), workbench.workDirectory());

			Path plugin = Files.writeString(temporary.resolve("plugin.jar"), "plugin content");
			Path stored = workbench.store(plugin);
			assertNotEquals(plugin, stored);
			assertTrue(stored.startsWith(temporary.resolve("workbench/store")));
			assertEquals("plugin content", Files.readString(stored));
			assertEquals(stored, workbench.store(plugin));

			Path data = Files.createDirectories(temporary.resolve("data/nested"));
			Files.writeString(data.resolve("value.txt"), "inside");
			assertEquals("inside", Files.readString(workbench.store(temporary.resolve("data")).resolve("nested/value.txt")));
		}
	}

	@Test
	void installsAPluginRebuiltOnTheEnginesMachineInTheNextGeneration() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			Path plugin = Files.writeString(temporary.resolve("plugin.jar"), "built");
			WorkspaceAsset asset = WorkspaceAsset.builder()
					.source(AssetSource.path(plugin))
					.target(Path.of("plugins/plugin.jar"))
					.build();
			Path workspace = workbench.workDirectory().resolve("scenario/run/lobby");
			ProcessFiles files = workbench.workspaces().files(workspace);

			try (PreparedWorkspace prepared = workbench.workspaces().prepare(WorkspaceRequest.builder()
					.root(workbench.workDirectory())
					.directory(workspace)
					.process(MinecraftServer.builder()
							.name("lobby")
							.platform("paper")
							.distribution(Distribution.remote("1.21.11", "132"))
							.build())
					.plan(WorkspacePlan.builder().asset(stored(workbench, asset)).build())
					.build())) {
				prepared.refresh(refresh(workbench, asset));
				Files.writeString(plugin, "rebuilt");
				assertEquals("built", files.read("plugins/plugin.jar"), "The first generation uses the prepared copy");

				prepared.refresh(refresh(workbench, asset));
				assertEquals("rebuilt", files.read("plugins/plugin.jar"));
			}
		}
	}

	/**
	 * Points an asset at the workbench's copy of its file, as the launcher does when it prepares the workspace.
	 */
	private static WorkspaceAsset stored(RemoteWorkbench workbench, WorkspaceAsset asset) {
		return asset.toBuilder().source(AssetSource.path(workbench.store(asset.source().path()))).build();
	}

	/**
	 * Hands the workbench the current content of an asset's file, as the launcher does before every generation.
	 */
	private static WorkspaceRefresh refresh(RemoteWorkbench workbench, WorkspaceAsset asset) {
		return WorkspaceRefresh.builder()
				.asset(new AssetRefresh(asset.target(), stored(workbench, asset).source()))
				.build();
	}

	@Test
	void readsAndWritesAProcessWorkspaceOnTheWorkbench() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			ProcessFiles files = workbench.workspaces().files(workbench.workDirectory().resolve("run/lobby"));
			files.write("config/server.properties", "motd=Anvil\n");

			assertEquals("motd=Anvil\n", files.read("config/server.properties"));
			assertEquals(List.of("config"), files.list(""));
			assertThrows(NoSuchFileException.class, () -> files.read("missing.txt"));
			assertTrue(files.delete("config"));
			assertTrue(files.location().contains("bench"));
		}
	}

	@Test
	void launchesAJvmOnTheWorkbenchAndCarriesItsStreams() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS);
		     ExecutionSession session = workbench.executions().get("local").open(ExecutionContext.builder().build())) {
			Process process = session.launch(JavaMainLaunch.builder()
					.classpathEntry(workbench.store(testClasses()))
					.mainClass(EchoWorker.class.getName())
					.argument("first")
					.javaVersion(Runtime.version().feature())
					.build());

			OutputStream input = process.getOutputStream();
			input.write("ping\n".getBytes(StandardCharsets.UTF_8));
			input.flush();

			assertEquals(
					"echo:ping:first",
					new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)).readLine()
			);
			assertEquals(
					"error:ping",
					new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8)).readLine()
			);
			assertEquals(3, process.waitFor());
			assertFalse(process.isAlive());
		}
	}

	@Test
	void keepsWhatAnEngineRunsWhenItsOtherConnectionEnds() throws Exception {
		try (RemoteWorkbench running = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			RemoteWorkbench other = RemoteWorkbench.connect(pairing, DOWNLOADS);
			Process process = echoWorker(running);
			List<ProcessHandle> earlier = workers();
			Process ended = echoWorker(other);
			ProcessHandle second = workers().stream().filter(worker -> !earlier.contains(worker)).findFirst().orElseThrow();
			other.close();

			second.onExit().get(20, TimeUnit.SECONDS);
			assertThrows(WorkbenchException.class, ended::isAlive);
			process.getOutputStream().write("ping\n".getBytes(StandardCharsets.UTF_8));
			process.getOutputStream().flush();
			assertEquals(3, process.waitFor());
		}
	}

	@Test
	void endsAWorkerWithItsExecutionSession() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			ExecutionSession session = workbench.executions().get("local").open(ExecutionContext.builder().build());
			session.launch(echo(workbench));
			ProcessHandle worker = workers().getFirst();
			session.close();

			worker.onExit().get(20, TimeUnit.SECONDS);
			assertTrue(workbench.facts().executions().contains("local"), "The engine's session goes on");
		}
	}

	@Test
	void endsWhatEveryEngineRunsWhenItCloses() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS)) {
			echoWorker(workbench);
			ProcessHandle worker = workers().getFirst();
			server.close();

			worker.onExit().get(20, TimeUnit.SECONDS);
			assertThrows(WorkbenchException.class, workbench::facts);
		}
	}

	private Process echoWorker(RemoteWorkbench workbench) throws Exception {
		return workbench.executions().get("local").open(ExecutionContext.builder().build()).launch(echo(workbench));
	}

	private JavaMainLaunch echo(RemoteWorkbench workbench) throws Exception {
		return JavaMainLaunch.builder()
				.classpathEntry(workbench.store(testClasses()))
				.mainClass(EchoWorker.class.getName())
				.argument("first")
				.javaVersion(Runtime.version().feature())
				.build();
	}

	/**
	 * The JVMs the workbench launched: it runs in this test's own JVM, so they are its children.
	 */
	private static List<ProcessHandle> workers() {
		return ProcessHandle.current().children().filter(ProcessHandle::isAlive).toList();
	}

	@Test
	void runsAProcessThroughAnExecutionSessionAndMirrorsItsPort() throws Exception {
		// The engine and the workbench share this machine, so the mirror takes another loopback address than the
		// process: 127.0.0.2 where the loopback has it, else the IPv6 loopback.
		InetAddress mirror = bindable(InetAddress.getByName("127.0.0.2"))
				? InetAddress.getByName("127.0.0.2")
				: InetAddress.getByName("::1");
		assumeTrue(bindable(mirror), "This machine's loopback offers no second address to mirror ports at");

		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DOWNLOADS, mirror);
		     ExecutionSession session = workbench.executions().get("local").open(ExecutionContext.builder().build())) {
			ProcessTarget target = session.prepare(ProcessRequest.builder()
					.name("listener")
					.workspace(workbench.workDirectory().resolve("run/listener"))
					.javaSelection(JavaSelection.builder()
							.requirement(JavaRequirement.builder().featureVersion(Runtime.version().feature()).build())
							.build())
					.build());
			Files.createDirectories(workbench.workDirectory().resolve("run/listener"));
			ProcessExecution execution = target.start(JavaCommand.builder()
					.jar(workbench.store(listeningJar()))
					.memoryMegabytes(512)
					.argument(Integer.toString(target.address().getPort()))
					.build());

			BufferedReader output = new BufferedReader(new InputStreamReader(execution.output(), StandardCharsets.UTF_8));
			String first = output.readLine();
			assertEquals("READY", first, () -> first + "\n" + output.lines().limit(5).toList());
			assertTrue(execution.diagnose(Duration.ofSeconds(30), "Thread.print").output().contains("Full thread dump"));
			try (Socket client = new Socket(mirror, target.address().getPort())) {
				assertEquals(
						"hello",
						new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8)).readLine()
				);
			}
			assertTrue(execution.await(Duration.ofSeconds(10)));
			execution.onExit().get();
			target.close();
		}
	}

	private Path testClasses() throws URISyntaxException {
		return Path.of(EchoWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI());
	}

	private Path listeningJar() throws Exception {
		Path jar = temporary.resolve("listening.jar");
		Manifest manifest = new Manifest();
		manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
		manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, ListeningProcess.class.getName());
		String entry = ListeningProcess.class.getName().replace('.', '/') + ".class";
		try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
			output.putNextEntry(new JarEntry(entry));
			Files.copy(testClasses().resolve(entry), output);
			output.closeEntry();
		}
		return jar;
	}

	private static boolean bindable(InetAddress address) {
		try (ServerSocket ignored = new ServerSocket(0, 1, address)) {
			return true;
		} catch (IOException unavailable) {
			return false;
		}
	}
}
