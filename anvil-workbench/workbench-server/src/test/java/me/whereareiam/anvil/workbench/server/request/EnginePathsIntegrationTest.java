package me.whereareiam.anvil.workbench.server.request;

import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.remote.RemoteWorkbench;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import me.whereareiam.anvil.workbench.server.WorkbenchServer;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a paired engine cannot name on the workbench's machine: anything outside the folders they share, and Java
 * where the operator lets nothing run on the machine itself.
 */
@Tag("integration")
class EnginePathsIntegrationTest {
	@TempDir
	Path temporary;

	private Path data;
	private Path secret;
	private WorkbenchServer server;
	private RemoteWorkbench workbench;

	@BeforeEach
	void connect() throws Exception {
		data = temporary.toRealPath().resolve("workbench");
		secret = Files.writeString(temporary.toRealPath().resolve("secret.txt"), "private");
		connect(ServerSettings.LOCAL);
	}

	private void connect(String execution) throws Exception {
		server = new WorkbenchServer(ServerSettings.read(data).toBuilder()
				.name("bench").bindAddress("127.0.0.1").port(0).clearExecutions().execution(execution).build());
		server.start();
		workbench = RemoteWorkbench.connect(
				WorkbenchConnection.pair("bench", "127.0.0.1:" + server.port(), server.newPairingCode(), "test-engine"),
				DownloadPolicy.builder().offline(true).build());
	}

	@AfterEach
	void disconnect() throws IOException {
		workbench.close();
		server.close();
	}

	@Test
	void refusesFilesOutsideTheSharedFolders() {
		assertRefused(() -> workbench.workspaces().files(temporary).read("secret.txt"));
		assertRefused(() -> workbench.workspaces().files(data.resolve("work/../..")).read("secret.txt"));
		assertRefused(() -> prepareWith(secret));
		assertRefused(() -> workbench.artifacts().obtain(URI.create("http://127.0.0.1:9/file"), temporary.resolve("file"), null));
	}

	@Test
	void refusesTheWorkbenchsOwnSecrets() {
		assertTrue(Files.exists(data.resolve("identity.p12")));
		assertRefused(() -> workbench.workspaces().files(data).readBytes("identity.p12"));
		assertRefused(() -> prepareWith(data.resolve("engines.json")));
	}

	@Test
	void refusesToDeleteOrRunOutsideTheSharedFolders() {
		assertRefused(() -> workbench.workspaces().deleteRunDirectory(temporary, temporary.resolve("run")));
		try (var session = workbench.executions().get("local").open(ExecutionContext.builder().build())) {
			assertRefused(() -> session.launch(JavaMainLaunch.builder().classpathEntry(temporary).mainClass("example.Worker").build()));
			assertRefused(() -> session.prepare(ProcessRequest.builder().name("server").workspace(temporary).build()));
		}
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void refusesAPathThatLeavesThroughASymbolicLink() throws IOException {
		Path run = Files.createDirectories(data.resolve("work/run"));
		Files.createSymbolicLink(run.resolve("escape"), temporary.toRealPath());

		assertRefused(() -> workbench.workspaces().files(run.resolve("escape")).read("secret.txt"));
		assertRefused(() -> prepareWith(run.resolve("escape/secret.txt")));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void runsNoProgramAnEngineNames() throws IOException {
		Path marker = temporary.toRealPath().resolve("ran");
		Path program = Files.writeString(temporary.resolve("java"), "#!/bin/sh\ntouch '" + marker + "'\n");
		assertTrue(program.toFile().setExecutable(true));

		assertRefused(() -> workbench.java().inspect(JavaSource.executable(program)));
		assertRefused(() -> workbench.java().resolve(java(), JavaSource.executable(program)));
		assertFalse(Files.exists(marker));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void runsNoJavaOnTheMachineWhereTheOperatorAllowsOnlyContainers() throws Exception {
		disconnect();
		connect(ServerSettings.DOCKER);
		Path marker = temporary.toRealPath().resolve("ran");
		Path program = Files.writeString(temporary.resolve("java"), "#!/bin/sh\ntouch '" + marker + "'\n");
		assertTrue(program.toFile().setExecutable(true));
		Path stored = workbench.store(program);
		stored.toFile().setExecutable(true);

		for (Executable request : List.<Executable>of(
				() -> workbench.java().inspect(JavaSource.executable(stored)),
				() -> workbench.java().resolve(java(), JavaSource.executable(stored)),
				() -> workbench.java().resolve(java(), null)))
			assertEquals("Workbench 'bench' runs no Java on its machine for an engine: its operator allows only execution = [docker]",
					assertThrows(WorkbenchException.class, request).getMessage());
		assertFalse(Files.exists(marker));
	}

	private void prepareWith(Path source) {
		Path root = workbench.workDirectory();
		workbench.workspaces().prepare(WorkspaceRequest.builder()
				.root(root)
				.directory(root.resolve("scenario/run/lobby"))
				.process(MinecraftServer.builder().name("lobby").platform("paper")
						.distribution(Distribution.remote("1.21.11", "132")).build())
				.plan(WorkspacePlan.builder()
						.asset(WorkspaceAsset.builder().source(AssetSource.path(source)).target(Path.of("copied.txt")).build()).build())
				.build());
	}

	private static JavaRequirement java() {
		return JavaRequirement.builder().featureVersion(Runtime.version().feature()).build();
	}

	private static void assertRefused(Executable request) {
		var refused = assertThrows(WorkbenchException.class, request);
		assertTrue(refused.getMessage().startsWith("Workbench 'bench' refuses the path "), refused.getMessage());
	}
}
