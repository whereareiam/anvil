package me.whereareiam.anvil.platform.planning.topology;

import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Negotiates one forwarding mode for each connected process component. */
public final class ForwardingNegotiator {
	public @NotNull ForwardingPlan negotiate(
			@NotNull ProcessTopology topology,
			@NotNull Map<String, PlatformProvider> providers
	) {
		List<ForwardingPlan.Group> groups = new ArrayList<>();
		for (ProcessTopology.Component component : topology.components()) {
			if (component.entry() == null) {
				groups.add(new ForwardingPlan.Group(component.processes(), ForwardingMode.NONE, false));
				continue;
			}

			groups.add(negotiate(component, topology, providers));
		}

		return new ForwardingPlan(groups);
	}

	private ForwardingPlan.Group negotiate(
			@NotNull ProcessTopology.Component component,
			@NotNull ProcessTopology topology,
			@NotNull Map<String, PlatformProvider> providers
	) {
		MinecraftProxy entry = component.entry();
		var compatible = new ArrayList<>(modes(entry, providers));
		for (String name : component.processes())
			compatible.retainAll(modes(topology.process(name), providers));

		if (compatible.isEmpty())
			throw new ScenarioValidationException("No common identity-forwarding mode for processes "
					+ supported(component, topology, providers)
					+ ". A server that gets forwarding from a mod or plugin the scenario installs declares its mode"
					+ " with forwarding(...)");

		ForwardingMode mode = compatible.getFirst();
		if (mode != ForwardingMode.NONE) requireOfflineServers(component, topology);
		if (mode == ForwardingMode.MODERN) requireMatchingProxies(component, topology, entry);

		return new ForwardingPlan.Group(component.processes(), mode, entry.onlineMode());
	}

	/**
	 * Refuses a forwarded server that authenticates players itself, which the proxy in front of it already did.
	 */
	private static void requireOfflineServers(ProcessTopology.Component component, ProcessTopology topology) {
		for (String name : component.processes())
			if (topology.process(name) instanceof MinecraftServer server && server.onlineMode())
				throw new ScenarioValidationException("Forwarded server '" + name + "' must use offline game authentication");
	}

	/**
	 * Refuses proxies of a modern-forwarding component whose authentication differs from the entry proxy's.
	 */
	private static void requireMatchingProxies(
			ProcessTopology.Component component,
			ProcessTopology topology,
			MinecraftProxy entry
	) {
		for (String name : component.processes())
			if (topology.process(name) instanceof MinecraftProxy proxy && proxy.onlineMode() != entry.onlineMode())
				throw new ScenarioValidationException(
						"Modern forwarding requires matching proxy authentication modes: " + component.processes());
	}

	/**
	 * Describes what each process supports, such as {@code lobby (neoforge 26.3) [NONE]}, so a refusal names the one
	 * that fits no other.
	 */
	private static String supported(
			ProcessTopology.Component component,
			ProcessTopology topology,
			Map<String, PlatformProvider> providers
	) {
		return component.processes().stream().map(topology::process)
				.map(process -> {
					String version = process.distribution().version();
					return process.name() + " (" + process.platform() + (version == null ? "" : " " + version) + ") "
							+ modes(process, providers);
				})
				.collect(Collectors.joining(", "));
	}

	/**
	 * Returns the mode a server's scenario sets up, or else the ones its platform does.
	 */
	private static List<ForwardingMode> modes(MinecraftProcess process, Map<String, PlatformProvider> providers) {
		if (process instanceof MinecraftServer server && server.forwarding() != null) return List.of(server.forwarding());

		return providers.get(process.platform()).forwardingModes();
	}
}
