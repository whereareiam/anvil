package me.whereareiam.anvil.player;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.player.account.AccountReservations;
import me.whereareiam.anvil.player.account.ProtocolAccountManager;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.api.library.ProtocolArtifactResolver;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.connection.DnsLookup;
import me.whereareiam.anvil.player.connection.RemoteAddressResolver;
import me.whereareiam.anvil.player.library.ProtocolLibraries;
import me.whereareiam.anvil.player.library.ProtocolLibrarySelector;
import me.whereareiam.anvil.player.manager.RunningPlayerManager;
import me.whereareiam.anvil.player.manager.model.PlayerEngine;
import me.whereareiam.anvil.player.model.PlayerEnvironment;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Selects a protocol library for each player and owns the player managers of one engine's scenarios, each of which
 * lazily creates the libraries its players select.
 */
public final class DefaultPlayerService implements AutoCloseable {
	private final @NotNull ProtocolLibraries libraries;
	private final @NotNull PlayerEngine engine;
	private final List<PlayerManager> managers = new CopyOnWriteArrayList<>();
	private boolean closed;

	/**
	 * Creates the player service for one engine without creating any protocol library.
	 *
	 * @param libraries installed protocol libraries
	 * @param options resolved engine options with an account directory
	 * @param cacheDirectory cache root where the scenarios' processes run, below which libraries cache artifacts
	 * @param artifacts verified artifact resolution where the scenarios' processes run
	 * @throws IllegalArgumentException when the cache or account directory is unresolved, or when the
	 * engine's library or a library with additional release data is not installed, or when additional
	 * release data is invalid
	 */
	public DefaultPlayerService(
			@NotNull ProtocolLibraryRegistry libraries,
			@NotNull EngineOptions options,
			@NotNull Path cacheDirectory,
			@NotNull ProtocolArtifactResolver artifacts
	) {
		Path accountsDirectory = options.accountsDirectory();
		if (accountsDirectory == null) throw new IllegalArgumentException("The player service requires a resolved account directory");
		if (options.protocolLibrary() != null) libraries.require(options.protocolLibrary());
		for (String library : options.protocolReleases().keySet()) libraries.require(library);

		ProtocolLibraryContext context = ProtocolLibraryContext.builder()
				.cacheDirectory(cacheDirectory)
				.accountsDirectory(accountsDirectory)
				.artifacts(artifacts)
				.build();
		this.libraries = new ProtocolLibraries(libraries, context, options.protocolReleases());
		// One engine: pools and directly selected accounts of every scenario share these reservations.
		AccountReservations reservations = new AccountReservations();

		this.engine = PlayerEngine.builder()
				.libraries(this.libraries::open)
				.selector(new ProtocolLibrarySelector(libraries.ids(), this.libraries::releases, options.protocolLibrary(),
						options.supportPolicy(), System.err::println))
				.accounts(new ProtocolAccountManager(libraries, accountsDirectory, reservations))
				.reservations(reservations)
				.remoteAddresses(new RemoteAddressResolver(new DnsLookup()))
				.onClosed(managers::remove)
				.build();
		// User-supplied release data is read now, so invalid files fail the engine instead of a later player.
		for (String library : options.protocolReleases().keySet()) this.libraries.releases(library);
	}

	/**
	 * Returns the engine-wide account manager aggregating every installed library's accounts.
	 *
	 * @return the account manager every scenario's player manager shares
	 */
	public @NotNull AccountManager accounts() {
		return engine.accounts();
	}

	/**
	 * Returns the libraries the scenario's players select when they declare none: the scenario's library,
	 * else the engine's, else, for the native version of each server and remote, the one library ranked strongest
	 * whose release the effective support policy permits. Callers validate these libraries before any
	 * process starts and leave every other library to the first player that selects it.
	 *
	 * <p>Ranking reads the release data of every installed library, without holding this service's lock,
	 * also for a scenario that never creates a player.</p>
	 *
	 * @param scenario scenario validated by {@link #prepare(AnvilScenario)}
	 * @return distinct library identifiers, without creating any library
	 */
	public @NotNull List<String> scenarioLibraries(@NotNull AnvilScenario scenario) {
		synchronized (this) {
			ensureOpen();
		}

		return engine.selector().scenarioLibraries(scenario);
	}

	/**
	 * Validates the scenario's library declaration before any process starts. A release that players would use by
	 * default for one of its servers or remotes but that cannot be launched, such as one without pinned checksums,
	 * prints a warning to standard error instead: a scenario that never creates such a player still runs, and
	 * creating one is refused.
	 *
	 * @param scenario scenario about to be prepared
	 * @throws ScenarioValidationException when the scenario names a library that is not installed
	 */
	public synchronized void prepare(@NotNull AnvilScenario scenario) {
		ensureOpen();
		engine.selector().validate(scenario);
	}

	/**
	 * Downloads the files of every release the scenario's players use by default, without creating any library.
	 *
	 * @param scenario scenario validated by {@link #prepare(AnvilScenario)}
	 */
	public void download(@NotNull AnvilScenario scenario) {
		synchronized (this) {
			ensureOpen();
		}

		for (ProtocolLibrarySelector.Selection selection : engine.selector().defaultReleases(scenario))
			libraries.download(selection.library(), selection.release());
	}

	/**
	 * Opens the player manager of one prepared scenario.
	 *
	 * @param scenario prepared scenario
	 * @param processes scenario processes resolved at player creation
	 * @param composer scenario-bound player composition
	 * @param environment where the scenario's workers run and reach its processes
	 * @return scenario-owned player manager
	 */
	public synchronized @NotNull PlayerManager open(
			@NotNull AnvilScenario scenario,
			@NotNull ScenarioProcesses processes,
			@NotNull ProtocolPlayerComposer composer,
			@NotNull PlayerEnvironment environment
	) {
		ensureOpen();
		RunningPlayerManager manager = new RunningPlayerManager(scenario, processes, composer, environment, engine);
		managers.add(manager);

		return manager;
	}

	/**
	 * Closes every scenario player manager with the libraries it created.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;

		closed = true;
		Throwable failure = null;
		for (PlayerManager manager : managers) failure = CleanupFailures.attempt(manager::close, failure);

		managers.clear();
		CleanupFailures.rethrow(failure);
	}

	private void ensureOpen() {
		if (closed) throw new IllegalStateException("Cannot use the player service after it is closed");
	}
}
