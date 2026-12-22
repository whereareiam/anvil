package me.whereareiam.anvil.player.manager;

import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The targets a scenario's players join, its servers, proxies and remotes, and the Minecraft version a player speaks
 * to each.
 */
final class PlayerTargets {
	private final AnvilScenario scenario;
	private final Map<String, MinecraftProcess> declarations;
	private final Map<String, MinecraftServer> servers;
	private final Map<String, RemoteEndpoint> remotes;

	PlayerTargets(@NotNull AnvilScenario scenario) {
		this.scenario = scenario;
		this.declarations = declarations(scenario);
		this.servers = scenario.servers().stream()
				.collect(Collectors.toUnmodifiableMap(MinecraftServer::name, Function.identity()));
		this.remotes = scenario.remotes().stream()
				.collect(Collectors.toUnmodifiableMap(RemoteEndpoint::name, Function.identity()));
	}

	/**
	 * Returns the name of the target the player joins: its connection's, else the scenario's entrypoint.
	 *
	 * @throws ScenarioValidationException when the scenario has no such target
	 */
	@NotNull String targetName(@NotNull PlayerOptions options) {
		String target = options.connection().target();
		String name = target == null ? scenario.entrypoint() : target;
		if (!declarations.containsKey(name) && !remotes.containsKey(name))
			throw new ScenarioValidationException("Player '" + options.name() + "' cannot connect to unknown target '"
					+ name + "'. Available: " + targetNames());

		return name;
	}

	@Nullable RemoteEndpoint remote(@NotNull String name) {
		return remotes.get(name);
	}

	@NotNull MinecraftProcess process(@NotNull String name) {
		return declarations.get(name);
	}

	/**
	 * Returns the one native version of the servers a process reaches, which the player's declared version must match.
	 */
	@NotNull MinecraftVersion version(@NotNull PlayerOptions options, @NotNull MinecraftProcess target) {
		Set<MinecraftVersion> nativeVersions = reachableServers(target).stream()
				.map(this::nativeVersion)
				.collect(Collectors.toCollection(LinkedHashSet::new));
		if (nativeVersions.isEmpty())
			throw new ScenarioValidationException("Connection target '" + target.name() + "' reaches no Minecraft servers");
		if (nativeVersions.size() > 1)
			throw new ScenarioValidationException("Connection target '" + target.name()
					+ "' reaches servers with different native versions " + nativeVersions
					+ "; no exact-fidelity client can traverse all of them");

		MinecraftVersion compatible = nativeVersions.iterator().next();
		if (options.clientVersion() == null) return compatible;
		if (!compatible.equals(clientVersion(options)))
			throw new ScenarioValidationException("Native client version '" + options.clientVersion()
					+ "' does not match servers reachable through '" + target.name()
					+ "' using version '" + compatible + "'");

		return compatible;
	}

	/**
	 * Returns the remote's declared version, which the player's declared version must match.
	 */
	@NotNull MinecraftVersion version(@NotNull PlayerOptions options, @NotNull RemoteEndpoint remote) {
		MinecraftVersion version;
		try {
			version = remote.nativeVersion();
		} catch (IllegalArgumentException invalid) {
			throw new ScenarioValidationException(invalid.getMessage(), invalid);
		}

		if (options.clientVersion() == null) return version;
		if (!version.equals(clientVersion(options)))
			throw new ScenarioValidationException("Native client version '" + options.clientVersion()
					+ "' does not match remote '" + remote.name() + "' using version '" + version + "'");

		return version;
	}

	private Collection<MinecraftServer> reachableServers(MinecraftProcess target) {
		if (target instanceof MinecraftServer server) return List.of(server);
		MinecraftProxy proxy = (MinecraftProxy) target;
		return proxy.servers().stream().map(servers::get).toList();
	}

	private MinecraftVersion nativeVersion(MinecraftServer server) {
		MinecraftVersion version;
		try {
			version = server.nativeVersion();
		} catch (IllegalArgumentException invalid) {
			throw new ScenarioValidationException("Server '" + server.name()
					+ "' declares an invalid native Minecraft version: " + invalid.getMessage(), invalid);
		}

		if (version == null)
			throw new ScenarioValidationException("Server '" + server.name() + "' does not declare its native Minecraft version");

		return version;
	}

	private MinecraftVersion clientVersion(PlayerOptions options) {
		try {
			return MinecraftVersion.parse(options.clientVersion());
		} catch (IllegalArgumentException invalid) {
			throw new ScenarioValidationException("Player '" + options.name() + "' declares an invalid client version: "
					+ invalid.getMessage(), invalid);
		}
	}

	private List<String> targetNames() {
		List<String> names = new ArrayList<>(declarations.keySet());
		names.addAll(remotes.keySet());

		return names;
	}

	private static Map<String, MinecraftProcess> declarations(AnvilScenario scenario) {
		Map<String, MinecraftProcess> result = new LinkedHashMap<>();
		scenario.servers().forEach(server -> result.put(server.name(), server));
		scenario.proxies().forEach(proxy -> result.put(proxy.name(), proxy));

		return Map.copyOf(result);
	}
}
