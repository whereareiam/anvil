package me.whereareiam.anvil.launcher.assembly;

import lombok.Getter;
import me.whereareiam.anvil.agent.client.api.AgentArtifactLocator;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnectionProvider;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.scenario.ScenarioFactory;
import me.whereareiam.anvil.capability.AgentExtensions;
import me.whereareiam.anvil.engine.CleanupFailures;
import me.whereareiam.anvil.engine.process.RetainedProcesses;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.managed.ManagedProcessService;
import me.whereareiam.anvil.launcher.adapter.execution.ExecutionPlanMapper;
import me.whereareiam.anvil.launcher.adapter.player.WorkbenchProtocolArtifacts;
import me.whereareiam.anvil.launcher.adapter.player.WorkbenchWorkerLauncher;
import me.whereareiam.anvil.launcher.adapter.provisioning.ArtifactPlatformSource;
import me.whereareiam.anvil.launcher.adapter.provisioning.ClasspathPlatformAgentSource;
import me.whereareiam.anvil.launcher.adapter.provisioning.ProvisionedPlatformJavaSource;
import me.whereareiam.anvil.launcher.assembly.process.ProcessLauncher;
import me.whereareiam.anvil.launcher.assembly.process.RetainedProcessSet;
import me.whereareiam.anvil.platform.planning.DefaultPlatformPlanner;
import me.whereareiam.anvil.platform.planning.topology.model.RetainedIdentity;
import me.whereareiam.anvil.player.DefaultPlayerService;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import me.whereareiam.anvil.workbench.remote.RemoteWorkbench;
import me.whereareiam.anvil.workbench.remote.pairing.Pairings;
import me.whereareiam.anvil.workbench.remote.pairing.WorkbenchChoice;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/**
 * Assembles shared launcher services and owns them until engine shutdown or failed construction.
 */
public final class LauncherAssembly implements AutoCloseable {
	private final @NotNull Workbench workbench;
	private final @NotNull DefaultPlayerService players;
	private final @NotNull RetainedProcesses<RetainedIdentity, RetainedProcessSet> retained = new RetainedProcesses<>();

	/**
	 * Shared factory used to prepare contexts while this assembly remains open.
	 */
	@Getter
	private final @NotNull ScenarioFactory scenarioFactory;
	private boolean closed;

	/**
	 * Acquires the shared services needed to prepare scenarios without starting a scenario.
	 * Failed construction releases every acquired service.
	 *
	 * @param options resolved engine options
	 * @param executions explicitly supplied execution providers, which serve only the workbench in this JVM
	 */
	public LauncherAssembly(@NotNull EngineOptions options, @NotNull List<ExecutionProvider> executions) {
		ProviderDiscovery discovery = new ProviderDiscovery();
		workbench = workbench(options, discovery.executions(executions));
		players = CleanupFailures.undoing(workbench::close, () -> new DefaultPlayerService(ProtocolLibraryRegistry.discover(),
				options, workbench.cacheDirectory(), new WorkbenchProtocolArtifacts(workbench), new WorkbenchWorkerLauncher(workbench)));
		scenarioFactory = CleanupFailures.undoing(workbench::close, () -> assemble(options, discovery));
	}

	/**
	 * Opens the workbench the options, the environment or the pairings choose: a paired one on another machine, or
	 * the one in this JVM, which alone has the runner's own execution providers.
	 */
	private static Workbench workbench(EngineOptions options, Map<String, ExecutionProvider> executions) {
		return WorkbenchChoice.chosen(options.workbench(), System.getenv(WorkbenchChoice.ENVIRONMENT), Pairings.standard())
				.<Workbench>map(pairing -> {
					System.err.println("[Anvil] Running scenarios on workbench '" + pairing.name() + "' at " + pairing.address());
					return RemoteWorkbench.connect(pairing, DownloadPolicy.of(options));
				})
				.orElseGet(() -> new LocalWorkbench(options, executions));
	}

	private ScenarioFactory assemble(EngineOptions options, ProviderDiscovery discovery) {
		return CleanupFailures.undoing(players::close, () -> {
			var locator = discovery.required(AgentArtifactLocator.class, "agent artifact locator");
			var platforms = new DefaultPlatformPlanner(options, discovery.platforms(),
					new ArtifactPlatformSource(workbench),
					new ClasspathPlatformAgentSource(locator, AgentExtensions.discover()),
					new ProvisionedPlatformJavaSource(workbench.java()));
			var execution = new ProcessLauncher(
					options,
					workbench,
					new ManagedProcessService(workbench.executions()),
					workbench.workspaces(),
					platforms,
					discovery.required(AgentConnectionProvider.class, "agent connection provider"),
					new ExecutionPlanMapper(options, workbench)
			);

			return new DefaultScenarioFactory(workbench, options.executionProviderId(), platforms, execution, players,
					retained);
		});
	}

	/**
	 * Stops the processes kept for the engine, then closes players before the workbench. Repeated calls
	 * have no effect, even after cleanup fails.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;

		closed = true;
		try (workbench; players) {
			retained.close();
		}
	}
}
