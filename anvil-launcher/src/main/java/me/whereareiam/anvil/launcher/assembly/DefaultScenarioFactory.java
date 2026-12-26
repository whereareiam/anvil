package me.whereareiam.anvil.launcher.assembly;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.client.ScenarioAgentDirectory;
import me.whereareiam.anvil.agent.client.api.AgentDirectory;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.ProcessGroup;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.ProcessLifetime;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioFactory;
import me.whereareiam.anvil.api.scenario.extension.ScenarioObserver;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.capability.process.ProcessCapabilityRuntime;
import me.whereareiam.anvil.engine.CleanupFailures;
import me.whereareiam.anvil.engine.process.RetainedProcesses;
import me.whereareiam.anvil.engine.scenario.RunningScenario;
import me.whereareiam.anvil.environment.execution.managed.ManagedProcessGroup;
import me.whereareiam.anvil.launcher.adapter.player.WorkbenchWorkerLauncher;
import me.whereareiam.anvil.launcher.adapter.process.ScenarioPlatforms;
import me.whereareiam.anvil.launcher.assembly.process.ProcessComposition;
import me.whereareiam.anvil.launcher.assembly.process.ProcessLauncher;
import me.whereareiam.anvil.launcher.assembly.process.ProcessLease;
import me.whereareiam.anvil.launcher.assembly.process.RetainedProcessSet;
import me.whereareiam.anvil.platform.api.PlatformPlanner;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.planning.topology.model.RetainedIdentity;
import me.whereareiam.anvil.player.DefaultPlayerService;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.model.PlayerEnvironment;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.requirement.RequirementCheck;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.stream.Stream;

/**
 * Prepares each scenario through scoped services and joins its process and player lifetimes. A scenario the
 * workbench cannot run is refused before anything of it is planned.
 */
@RequiredArgsConstructor
public final class DefaultScenarioFactory implements ScenarioFactory {
	private final @NotNull Workbench workbench;
	private final @NotNull String defaultExecutionProviderId;
	private final @NotNull PlatformPlanner platforms;
	private final @NotNull ProcessLauncher execution;
	private final @NotNull DefaultPlayerService players;
	private final @NotNull RetainedProcesses<RetainedIdentity, RetainedProcessSet> retained;

	/**
	 * Makes the session servers on this machine's loopback that processes verify logins with, such as a test's
	 * Yggdrasil stand-in, reachable where the workbench runs the processes.
	 */
	private void exposeSessionServers(AnvilScenario scenario) {
		Stream.concat(scenario.servers().stream(), scenario.proxies().stream())
				.map(MinecraftProcess::sessionServer)
				.filter(server -> server != null && server.getHost() != null && server.getPort() > 0)
				.filter(server -> loopback(server.getHost()))
				.forEach(server -> {
					try {
						workbench.expose(server.getPort());
					} catch (IOException failure) {
						throw new ProvisioningException("Could not make session server " + server + " reachable from workbench '"
								+ workbench.name() + "'", failure);
					}
				});
	}

	/**
	 * Tells whether a session server's host is this machine's loopback; a host that does not resolve is not.
	 */
	private static boolean loopback(String host) {
		try {
			return InetAddress.getByName(host).isLoopbackAddress();
		} catch (UnknownHostException unresolved) {
			return false;
		}
	}

	@Override
	public @NotNull ScenarioContext create(@NotNull AnvilScenario scenario, @Nullable ScenarioObserver observer) {
		RequirementCheck.require(scenario, defaultExecutionProviderId, workbench.facts());
		exposeSessionServers(scenario);
		var plan = platforms.plan(scenario);
		players.prepare(plan.scenario());

		// Processes with the engine lifetime already run; the scenario's own are prepared against them.
		ProcessLease lease = ProcessLease.take(plan, retained, execution);
		PlatformPlan own = lease.ownPlan();
		ScenarioAgentDirectory agents = new ScenarioAgentDirectory();
		AgentDirectory reachable = lease.agents(agents);
		ScenarioPlatforms platforms = new ScenarioPlatforms(reachable);

		CleanupFailures.Cleanup releaseLease = () -> lease.release(true);
		ProcessCapabilityRuntime capabilities = CleanupFailures.undoing(releaseLease,
				() -> ProcessComposition.discover(own, agents, platforms));
		ProtocolPlayerComposer composer = CleanupFailures.undoing(releaseLease,
				() -> PlayerComposition.create(players.scenarioLibraries(plan.scenario())));
		ManagedProcessGroup started = CleanupFailures.undoing(releaseLease,
				() -> execution.prepare(own, agents, capabilities, observer, lease.addresses()));
		ProcessGroup prepared = lease.join(started);

		ProcessGroup processes = CleanupFailures.undoing(() -> prepared.finish(false), () -> capabilities.bind(prepared));

		return CleanupFailures.undoing(() -> processes.finish(false), () -> {
			lease.announce(observer);
			var manager = players.open(plan.scenario(), processes, composer, PlayerEnvironment.builder()
					.workers(new WorkbenchWorkerLauncher(workbench, started))
					.workerAddresses(started::workerAddress)
					.sourceAddressesPreserved(execution.preservesClientAddress(plan))
					.machineLoopbackShared(execution.connectsEnvironments(plan))
					.build());

			return new RunningScenario(plan.scenario(), processes, manager);
		});
	}

	/**
	 * Prepares the scenario's processes on their own, which obtains their software, and downloads its players'
	 * libraries.
	 */
	@Override
	public void download(@NotNull AnvilScenario scenario) {
		create(softwareOf(scenario), null).finish(true);
		players.download(scenario);
	}

	/**
	 * Returns the scenario with empty workspaces, so a download touches none of the declared ones, and without the
	 * engine lifetime, because preparing against engine processes starts them.
	 */
	private static AnvilScenario softwareOf(AnvilScenario scenario) {
		WorkspacePlan empty = WorkspacePlan.builder().build();
		List<MinecraftServer> servers = scenario.servers().stream()
				.map(server -> server.toBuilder().workspace(empty).lifetime(ProcessLifetime.SCENARIO).build())
				.toList();
		List<MinecraftProxy> proxies = scenario.proxies().stream()
				.map(proxy -> proxy.toBuilder().workspace(empty).lifetime(ProcessLifetime.SCENARIO).build())
				.toList();

		return scenario.toBuilder().clearServers().servers(servers).clearProxies().proxies(proxies).build();
	}
}
