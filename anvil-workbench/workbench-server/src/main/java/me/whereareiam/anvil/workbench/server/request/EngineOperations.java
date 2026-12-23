package me.whereareiam.anvil.workbench.server.request;

import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.artifact.model.ArtifactRequest;
import me.whereareiam.anvil.workbench.protocol.execution.model.ExecutionRequest;
import me.whereareiam.anvil.workbench.protocol.file.model.FileRequest;
import me.whereareiam.anvil.workbench.protocol.java.model.JavaRequest;
import me.whereareiam.anvil.workbench.protocol.launch.model.LaunchRequest;
import me.whereareiam.anvil.workbench.protocol.model.Done;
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
import me.whereareiam.anvil.workbench.server.session.EngineSession;
import org.jetbrains.annotations.NotNull;


/**
 * Carries out the requests of one session on the workbench under its engine's download policy, each subject
 * exhaustively: the compiler reports a request a subject does not answer. Objects that outlive one request are held as
 * handles of the session.
 */
public final class EngineOperations {
	private final @NotNull WorkbenchHost host;
	private final @NotNull Workbench workbench;
	private final @NotNull EngineSession session;
	private final @NotNull ProvisioningOperations provisioning;
	private final @NotNull ExecutionOperations executions;

	/**
	 * Creates the operations of an admitted engine's session.
	 *
	 * @param host what every engine connection shares
	 * @param workbench the workbench under the engine's download policy, as {@link #admit} returned it
	 * @param session session that holds what the requests create
	 */
	public EngineOperations(@NotNull WorkbenchHost host, @NotNull Workbench workbench, @NotNull EngineSession session) {
		this.host = host;
		this.workbench = workbench;
		this.session = session;

		EnginePaths paths = new EnginePaths(host.settings());
		this.provisioning = new ProvisioningOperations(workbench, session.handles(), paths);
		this.executions = new ExecutionOperations(workbench, session.handles(), paths);
	}

	/**
	 * Admits an engine by its first request, which must greet the workbench: nothing is downloaded for an engine before
	 * its greeting told what may be.
	 *
	 * @param host what every engine connection shares
	 * @param first the engine's first request
	 * @return the workbench under the engine's download policy
	 * @throws WorkbenchException when the engine does not greet, speaks another protocol version or asks for downloads
	 *         the operator forbids
	 */
	public static @NotNull Workbench admit(@NotNull WorkbenchHost host, @NotNull WorkbenchRequest<?> first) {
		if (!(first instanceof Hello hello))
			throw new WorkbenchException("An engine must greet the workbench before it sends " + first.getClass().getSimpleName());
		if (hello.version() != WireProtocol.VERSION)
			throw new WorkbenchException("This workbench speaks protocol " + WireProtocol.VERSION + ", but the engine speaks "
					+ hello.version() + "; run the same Anvil version on both");

		return host.workbench().under(host.settings().restrict(hello.downloads()));
	}

	/**
	 * Carries out one request.
	 *
	 * @param request the engine's request
	 * @return its answer, of the request's answer type
	 * @throws Exception the failure the engine receives
	 */
	public @NotNull WorkbenchAnswer handle(@NotNull WorkbenchRequest<?> request) throws Exception {
		return switch (request) {
			case WorkbenchSetupRequest<?> setup -> setup(setup);
			case StoreRequest<?> store -> store(store);
			case LaunchRequest<?> launch -> executions.launch(launch);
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
			case Hello ignored -> greeting();
			case ReadFacts ignored -> new ReportedFacts(host.settings().restrict(workbench.facts()));
			case Expose expose -> {
				session.exposures().expose(expose.port());
				yield new Done();
			}
		};
	}

	private Greeting greeting() {
		return new Greeting(session.id(), host.settings().name(), workbench.workDirectory(), workbench.cacheDirectory(),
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
}
