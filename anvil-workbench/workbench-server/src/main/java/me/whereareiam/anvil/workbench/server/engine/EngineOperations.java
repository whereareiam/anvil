package me.whereareiam.anvil.workbench.server.engine;

import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ArtifactRequest;
import me.whereareiam.anvil.workbench.protocol.execution.model.ExecutionRequest;
import me.whereareiam.anvil.workbench.protocol.file.model.FileRequest;
import me.whereareiam.anvil.workbench.protocol.java.model.JavaRequest;
import me.whereareiam.anvil.workbench.protocol.launch.model.AwaitLaunched;
import me.whereareiam.anvil.workbench.protocol.launch.model.DestroyLaunched;
import me.whereareiam.anvil.workbench.protocol.launch.model.Launch;
import me.whereareiam.anvil.workbench.protocol.launch.model.LaunchRequest;
import me.whereareiam.anvil.workbench.protocol.launch.model.LaunchedExit;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.Handle;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import me.whereareiam.anvil.workbench.protocol.store.model.FindStored;
import me.whereareiam.anvil.workbench.protocol.store.model.StoreRequest;
import me.whereareiam.anvil.workbench.protocol.store.model.StoredFile;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Expose;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Greeting;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.protocol.workbench.model.OfferedExecution;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReadFacts;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReportedFacts;
import me.whereareiam.anvil.workbench.protocol.workbench.model.WorkbenchSetupRequest;
import me.whereareiam.anvil.workbench.protocol.workspace.model.WorkspaceProvisioningRequest;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import me.whereareiam.anvil.workbench.server.handle.HandleKind;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.TimeUnit;

/**
 * Carries out one engine's requests on the workbench, each subject exhaustively: the compiler reports a request a
 * subject does not answer. Objects that outlive one request are held as handles for the engine.
 */
final class EngineOperations {
	private final @NotNull WorkbenchHost host;
	private final @NotNull String owner;
	private final @NotNull Exposures exposures;
	private final @NotNull ProvisioningOperations provisioning;
	private final @NotNull ExecutionOperations executions;

	EngineOperations(@NotNull WorkbenchHost host, @NotNull String owner, @NotNull Exposures exposures) {
		this.host = host;
		this.owner = owner;
		this.exposures = exposures;

		this.provisioning = new ProvisioningOperations(host.workbench(), host.handles(), owner);
		this.executions = new ExecutionOperations(host.workbench(), host.handles(), owner);
	}

	/**
	 * Carries out one request.
	 *
	 * @param request the engine's request
	 * @return its answer, of the request's answer type
	 * @throws Exception the failure the engine receives
	 */
	@NotNull WorkbenchAnswer handle(@NotNull WorkbenchRequest<?> request) throws Exception {
		return switch (request) {
			case WorkbenchSetupRequest<?> setup -> setup(setup);
			case StoreRequest<?> store -> store(store);
			case LaunchRequest<?> launch -> launch(launch);
			case ArtifactRequest<?> artifact -> provisioning.artifact(artifact);
			case JavaRequest<?> java -> provisioning.java(java);
			case WorkspaceProvisioningRequest<?> workspace -> provisioning.workspace(workspace);
			case FileRequest<?> file -> provisioning.file(file);
			case ExecutionRequest<?> execution -> executions.handle(execution);
			default -> throw new UnsupportedOperationException("The workbench answers no " + request.getClass().getSimpleName());
		};
	}

	private WorkbenchAnswer setup(WorkbenchSetupRequest<?> request) throws Exception {
		return switch (request) {
			case Hello hello -> greet(hello);
			case ReadFacts ignored -> new ReportedFacts(host.settings().restrict(host.workbench().facts()));
			case Expose expose -> {
				exposures.expose(expose.port());
				yield new Done();
			}
		};
	}

	private Greeting greet(Hello hello) {
		if (hello.version() != WireProtocol.VERSION)
			throw new IllegalStateException("This workbench speaks protocol " + WireProtocol.VERSION + ", but the engine speaks "
					+ hello.version() + "; run the same Anvil version on both");

		Workbench workbench = host.workbench();

		return new Greeting(host.settings().name(), workbench.workDirectory(), workbench.cacheDirectory(),
				workbench.executions().entrySet().stream().map(entry -> offered(entry.getKey(), entry.getValue())).toList());
	}

	/**
	 * Offers a provider under the name the workbench offers it by, which differs from its own where the policy lets
	 * Docker run what scenarios run locally.
	 */
	private static OfferedExecution offered(String name, BoundExecutionProvider provider) {
		return new OfferedExecution(name, provider.preservesClientAddress(), provider.connectsEnvironments());
	}

	private WorkbenchAnswer store(StoreRequest<?> request) {
		return switch (request) {
			case FindStored find -> new StoredFile(host.uploads().find(find.sha256(), find.name()));
		};
	}

	private WorkbenchAnswer launch(LaunchRequest<?> request) throws Exception {
		return switch (request) {
			case Launch launch -> {
				Process process = host.workbench().launch(launch.launch());
				yield new Handle(host.handles().register(owner, HandleKind.LAUNCHED, process, process::destroyForcibly));
			}
			case AwaitLaunched await -> {
				Process process = host.handles().get(owner, await.handle(), HandleKind.LAUNCHED);
				if (await.timeoutMillis() < 0) yield new LaunchedExit(process.waitFor());
				yield new LaunchedExit(process.waitFor(await.timeoutMillis(), TimeUnit.MILLISECONDS) ? process.exitValue() : null);
			}
			case DestroyLaunched destroy -> {
				Process process = host.handles().get(owner, destroy.handle(), HandleKind.LAUNCHED);
				if (destroy.force()) process.destroyForcibly();
				else process.destroy();
				yield new Done();
			}
		};
	}
}
