package me.whereareiam.anvil.platform.planning.topology;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.ProcessLifetime;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.api.model.ProcessPlan;
import me.whereareiam.anvil.platform.planning.topology.model.RetainedIdentity;
import me.whereareiam.anvil.platform.planning.topology.model.RetainedProcessIdentity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Divides a planned scenario into the processes that outlive it and the processes it starts itself.
 * The processes that outlive it are planned as a scenario of their own, so that they get their own
 * workspaces and execution environment.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class LifetimeSplit {
	private final @NotNull PlatformPlan scenario;
	/**
	 * The plan of the processes that outlive the scenario, as a scenario of their own.
	 *
	 * @return plan to start those processes from when none are running yet
	 */
	@Getter
	private final @NotNull PlatformPlan retained;

	/**
	 * Divides a plan by the declared lifetime of its processes. Remotes run outside Anvil, so they stay with the
	 * scenario.
	 *
	 * @param scenario plan of the whole scenario
	 * @return the division, or null when no process of the scenario outlives it
	 */
	public static @Nullable LifetimeSplit of(@NotNull PlatformPlan scenario) {
		AnvilScenario declaration = scenario.scenario();
		List<MinecraftServer> servers = declaration.servers().stream().filter(LifetimeSplit::retained).toList();
		List<MinecraftProxy> proxies = declaration.proxies().stream().filter(LifetimeSplit::retained).toList();

		List<String> names = new ArrayList<>();
		servers.forEach(server -> names.add(server.name()));
		proxies.forEach(proxy -> names.add(proxy.name()));
		if (names.isEmpty()) return null;

		AnvilScenario own = declaration.toBuilder()
				.name("engine-" + String.join("-", names))
				.metadata(null)
				.entrypoint(names.contains(declaration.entrypoint()) ? declaration.entrypoint() : names.getFirst())
				.clearServers()
				.servers(servers)
				.clearProxies()
				.proxies(proxies)
				.clearRemotes()
				// Containers belong to the scenario that declares them; processes kept for the engine outlive them.
				.clearContainers()
				.setupHook(null)
				.build();
		PlatformPlan.PlatformPlanBuilder retained = PlatformPlan.builder().scenario(own);
		names.forEach(name -> retained.process(name, scenario.processes().get(name)));

		return new LifetimeSplit(scenario, retained.build());
	}

	/**
	 * Returns what makes two declarations the same running processes: the process declarations with their
	 * workspaces, Java and arguments, the negotiated forwarding mode, and the scenario's execution
	 * provider, network policy and timeouts. The forwarding secret is left out, because a scenario adopts
	 * the one its processes already run with.
	 *
	 * @return value that is equal for declarations of the same running processes
	 */
	public @NotNull RetainedIdentity identity() {
		AnvilScenario declaration = retained.scenario();

		return RetainedIdentity.builder()
				.executionProviderId(declaration.executionProviderId())
				.networkPolicy(declaration.networkPolicy())
				.processTimeouts(declaration.processTimeouts())
				.processes(retained.processes().values().stream().map(LifetimeSplit::identity).toList())
				.build();
	}

	/**
	 * Returns the plan of the processes the scenario starts itself. A process that is connected to one that
	 * outlives the scenario adopts the forwarding settings that process runs with.
	 *
	 * @param running plan the running processes were started from, which may come from an earlier scenario
	 * @return the scenario's plan without the processes that outlive it
	 */
	public @NotNull PlatformPlan own(@NotNull PlatformPlan running) {
		Set<String> lent = retained.processes().keySet();
		Map<ForwardingConfiguration, ForwardingConfiguration> adopted = new HashMap<>();
		running.processes().forEach((name, process) ->
				adopted.put(scenario.processes().get(name).forwarding(), process.forwarding()));

		PlatformPlan.PlatformPlanBuilder own = PlatformPlan.builder().scenario(scenario.scenario());
		scenario.processes().forEach((name, process) -> {
			if (lent.contains(name)) return;

			ForwardingConfiguration planned = process.forwarding();
			own.process(name, process.toBuilder().forwarding(adopted.getOrDefault(planned, planned)).build());
		});

		return own.build();
	}

	private static boolean retained(MinecraftProcess process) {
		return process.lifetime() == ProcessLifetime.ENGINE;
	}

	private static RetainedProcessIdentity identity(ProcessPlan process) {
		return RetainedProcessIdentity.builder()
				.declaration(process.declaration())
				.workspace(process.workspace())
				.javaSelection(process.javaSelection())
				.forwarding(process.forwarding().mode())
				.proxyOnlineMode(process.forwarding().proxyOnlineMode())
				.jvmArguments(process.jvmArguments())
				.programArguments(process.programArguments())
				.build();
	}
}
