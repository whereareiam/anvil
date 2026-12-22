package me.whereareiam.anvil.player.library;

import lombok.Value;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Selects the protocol library and exact release for each simulated player.
 *
 * <p>A player uses its own {@code protocolLibrary}, else the scenario's, else the engine's. Without a
 * declaration, every installed library whose release lists the player's Minecraft version is ranked by
 * {@link SupportLevel}; the strongest wins and a tie is refused. The selected release is then checked
 * against the scenario's support policy, falling back to the engine's, and must be
 * {@link ProtocolRelease#isLaunchable() launchable}; a release that is not only produces a warning while the
 * scenario is prepared and refuses the player that selects it.</p>
 */
public final class ProtocolLibrarySelector {
	private final Collection<String> libraries;
	private final Function<String, List<ProtocolRelease>> releases;
	private final @Nullable String engineLibrary;
	private final SupportPolicy enginePolicy;
	private final Consumer<String> notices;
	private final Set<String> reported = ConcurrentHashMap.newKeySet();

	/**
	 * Creates a selector over installed libraries.
	 *
	 * @param libraries installed library identifiers in discovery order
	 * @param releases releases of one installed library
	 * @param engineLibrary library the engine declares, or null to rank installed libraries
	 * @param enginePolicy support policy the engine declares, used when a scenario declares none
	 * @param notices receives information and warning lines
	 */
	public ProtocolLibrarySelector(
			@NotNull Collection<String> libraries,
			@NotNull Function<String, List<ProtocolRelease>> releases,
			@Nullable String engineLibrary,
			@NotNull SupportPolicy enginePolicy,
			@NotNull Consumer<String> notices
	) {
		this.libraries = List.copyOf(libraries);
		this.releases = releases;
		this.engineLibrary = engineLibrary;
		this.enginePolicy = enginePolicy;
		this.notices = notices;
	}

	/**
	 * Checks a scenario before any process starts. A library the scenario names must be installed. A release that
	 * cannot be launched, but that players would use by default for one of the scenario's servers or remotes, only
	 * produces a warning: the release of the scenario's or engine's library for the target's native version, else the
	 * release of the one strongest library. The scenario may never create such a player, and each player may declare
	 * another library, so creating a player that selects the release is what fails.
	 *
	 * @param scenario scenario about to be prepared
	 * @throws ScenarioValidationException when the scenario names a library that is not installed
	 */
	public void validate(@NotNull AnvilScenario scenario) {
		if (scenario.protocolLibrary() != null)
			requireInstalled(scenario.protocolLibrary(), "Scenario '" + scenario.name() + "'");

		for (Map.Entry<String, MinecraftVersion> target : nativeVersions(scenario).entrySet()) {
			Optional<Selection> selection = defaultSelection(scenario, target.getValue());
			if (selection.isEmpty() || selection.get().release().isLaunchable()) continue;

			notices.accept("[Anvil] Warning: scenario '" + scenario.name() + "' cannot create players for "
					+ target.getKey() + " unless they declare another protocol library: "
					+ selection.get().release().launchRefusal());
		}
	}

	/**
	 * Returns the libraries the scenario's players select when they declare none: the scenario's library,
	 * else the engine's, else, for the native version of each of the scenario's servers and remotes, the one library
	 * ranked strongest when the effective support policy permits its release. A tie, a release the policy
	 * refuses and a target without a valid native version add nothing, because no player selects a library
	 * that way without declaring one; such a player reports the reason when it is created.
	 *
	 * <p>Ranking reads the release data of every installed library, so a library whose release data cannot
	 * be read fails the scenario here, even before any player exists.</p>
	 *
	 * @param scenario validated scenario
	 * @return distinct library identifiers, ranked libraries in the order of the servers, then the remotes
	 */
	public @NotNull List<String> scenarioLibraries(@NotNull AnvilScenario scenario) {
		if (scenario.protocolLibrary() != null) return List.of(scenario.protocolLibrary());
		if (engineLibrary != null) return List.of(engineLibrary);

		SupportPolicy policy = policy(scenario);
		Set<String> ranked = new LinkedHashSet<>();
		for (MinecraftVersion version : nativeVersions(scenario).values()) {
			List<Selection> strongest = strongest(version);
			if (strongest.size() != 1 || !policy.permits(strongest.getFirst().level())) continue;

			ranked.add(strongest.getFirst().library());
		}

		return List.copyOf(ranked);
	}

	/**
	 * Selects one player's library and release.
	 *
	 * @param options player declaration, possibly naming a library
	 * @param scenario owning scenario, possibly naming a library and a support policy
	 * @param version the player's exact Minecraft version
	 * @return the selected library and release, permitted by the effective support policy
	 * @throws ScenarioValidationException when no permitted, launchable release can be selected
	 */
	public @NotNull Selection select(@NotNull PlayerOptions options, @NotNull AnvilScenario scenario, @NotNull MinecraftVersion version) {
		String player = "player '" + options.name() + "'";
		String declared = declared(options, scenario);
		Selection selection = declared == null ? rank(player, version) : declared(player, declared, version);

		apply(policy(scenario), selection, version);
		if (!selection.release().isLaunchable())
			throw new ScenarioValidationException("Cannot create " + player + ": " + selection.release().launchRefusal());

		return selection;
	}

	private Optional<Selection> defaultSelection(AnvilScenario scenario, MinecraftVersion version) {
		String declared = scenario.protocolLibrary() == null ? engineLibrary : scenario.protocolLibrary();
		if (declared != null) return release(declared, version).map(release -> new Selection(declared, release, release.support(version)));

		List<Selection> strongest = strongest(version);

		return strongest.size() == 1 ? Optional.of(strongest.getFirst()) : Optional.empty();
	}

	private SupportPolicy policy(AnvilScenario scenario) {
		return scenario.supportPolicy() == null ? enginePolicy : scenario.supportPolicy();
	}

	private @Nullable String declared(PlayerOptions options, AnvilScenario scenario) {
		if (options.protocolLibrary() != null) return options.protocolLibrary();
		if (scenario.protocolLibrary() != null) return scenario.protocolLibrary();

		return engineLibrary;
	}

	private Selection declared(String player, String library, MinecraftVersion version) {
		requireInstalled(library, "Simulated " + player);

		ProtocolRelease release = release(library, version).orElseThrow(() -> new ScenarioValidationException(
				"Protocol library '" + library + "' selected for " + player + " does not support Minecraft " + version
						+ ". Supported: " + versions(library)));

		return new Selection(library, release, release.support(version));
	}

	private Selection rank(String player, MinecraftVersion version) {
		List<Selection> strongest = strongest(version);
		if (strongest.isEmpty())
			throw new ScenarioValidationException("No installed protocol library supports Minecraft " + version
					+ " for " + player + ". Installed: " + libraries);
		if (strongest.size() > 1)
			throw new ScenarioValidationException("Protocol libraries " + strongest.stream().map(Selection::library).toList()
					+ " support Minecraft " + version + " equally (" + strongest.getFirst().level() + ") for " + player
					+ "; set protocolLibrary on the player, scenario, or engine to choose one");

		return strongest.getFirst();
	}

	private List<Selection> strongest(MinecraftVersion version) {
		List<Selection> strongest = new ArrayList<>();
		for (String library : libraries) {
			Optional<ProtocolRelease> release = release(library, version);
			if (release.isEmpty()) continue;

			Selection candidate = new Selection(library, release.get(), release.get().support(version));
			if (!strongest.isEmpty() && candidate.level().compareTo(strongest.getFirst().level()) > 0) continue;
			if (!strongest.isEmpty() && candidate.level().compareTo(strongest.getFirst().level()) < 0) strongest.clear();
			strongest.add(candidate);
		}

		return strongest;
	}

	/**
	 * Returns the valid native version of each server and remote, the targets whose version a player adopts, keyed
	 * by a label naming the target.
	 */
	private static Map<String, MinecraftVersion> nativeVersions(AnvilScenario scenario) {
		Map<String, MinecraftVersion> versions = new LinkedHashMap<>();
		for (MinecraftServer server : scenario.servers())
			nativeVersion(server::nativeVersion).ifPresent(version -> versions.put("server '" + server.name() + "'", version));
		for (RemoteEndpoint remote : scenario.remotes())
			nativeVersion(remote::nativeVersion).ifPresent(version -> versions.put("remote '" + remote.name() + "'", version));

		return versions;
	}

	private static Optional<MinecraftVersion> nativeVersion(Supplier<MinecraftVersion> version) {
		try {
			return Optional.ofNullable(version.get());
		} catch (IllegalArgumentException invalid) {
			return Optional.empty();
		}
	}

	private void apply(SupportPolicy policy, Selection selection, MinecraftVersion version) {
		String subject = "protocol library '" + selection.library() + "' release '"
				+ selection.release().libraryVersion() + "' with Minecraft " + version;
		if (!policy.permits(selection.level()))
			throw new ScenarioValidationException("The " + policy + " support policy refuses " + subject
					+ " because it is " + selection.level());

		String key = selection.library() + '|' + selection.release().libraryVersion() + '|' + version;
		if (selection.level() == SupportLevel.COMPATIBLE && reported.add(key))
			notices.accept("[Anvil] Info: " + subject + " is supported by Anvil's release data but not live-tested.");
		if (selection.level() == SupportLevel.UNTESTED && reported.add(key))
			notices.accept("[Anvil] Warning: " + subject + " is untested; the " + policy
					+ " support policy runs it anyway.");
	}

	private Optional<ProtocolRelease> release(String library, MinecraftVersion version) {
		for (ProtocolRelease release : releases.apply(library))
			if (release.minecraftVersions().contains(version)) return Optional.of(release);

		return Optional.empty();
	}

	private List<String> versions(String library) {
		List<String> versions = new ArrayList<>();
		for (ProtocolRelease release : releases.apply(library))
			release.minecraftVersions().forEach(version -> versions.add(version.toString()));

		return versions;
	}

	private void requireInstalled(String library, String owner) {
		if (!libraries.contains(library))
			throw new ScenarioValidationException(owner + " selects unknown protocol library '" + library
					+ "'. Installed: " + libraries);
	}

	/**
	 * Library and release selected for one player.
	 */
	@Value
	public static class Selection {
		/**
		 * Protocol-library identifier.
		 */
		@NotNull String library;

		/**
		 * Release listing the player's version.
		 */
		@NotNull ProtocolRelease release;

		/**
		 * Support level of the release for that version.
		 */
		@NotNull SupportLevel level;
	}
}
