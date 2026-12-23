package me.whereareiam.anvil.player.manager;

import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.api.player.account.AccountPool;
import me.whereareiam.anvil.api.player.account.AccountPool.AccountLease;
import me.whereareiam.anvil.api.player.account.model.AuthenticationAccount;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.player.CleanupFailures;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.connection.GameConnectionResolver;
import me.whereareiam.anvil.player.library.ScenarioLibraries;
import me.whereareiam.anvil.player.manager.model.PlayerEngine;
import me.whereareiam.anvil.player.model.PlayerEnvironment;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;

/**
 * Default context-owned simulated-player factory and registry.
 *
 * <p>A player joins a server or proxy the scenario runs at its listener's address, or a remote at the address the
 * vanilla client resolves from the remote's typed address. A remote has no process: Anvil knows neither how it
 * authenticates nor where it listens, so the player's own login decides how it signs in and no source address
 * applies.</p>
 */
public final class RunningPlayerManager implements PlayerManager, AccountManager {
	private final @NotNull PlayerEngine engine;
	private final @NotNull ScenarioLibraries libraries;
	private final @NotNull OnlinePlayers online;
	private final @NotNull PlayerCreation creation;

	/**
	 * Creates the player manager of one scenario.
	 *
	 * @param scenario prepared scenario
	 * @param processes scenario processes resolved at player creation
	 * @param composer scenario-bound player composition
	 * @param environment where the scenario's workers run and reach its processes
	 * @param engine what every scenario's manager of the engine shares
	 */
	public RunningPlayerManager(
			@NotNull AnvilScenario scenario,
			@NotNull ScenarioProcesses processes,
			@NotNull ProtocolPlayerComposer composer,
			@NotNull PlayerEnvironment environment,
			@NotNull PlayerEngine engine
	) {
		this.engine = engine;
		this.libraries = engine.libraries().apply(environment.workers());
		this.online = new OnlinePlayers(scenario.name(), engine.reservations());
		this.creation = new PlayerCreation(
				scenario,
				engine,
				libraries,
				composer,
				new PlayerTargets(scenario),
				new PlayerOptionsValidator(engine.accounts()),
				new GameConnectionResolver(engine.remoteAddresses(), processes, environment),
				online
		);
	}

	@Override
	public @NotNull Collection<AuthenticationAccount> list() { return engine.accounts().list(); }

	@Override
	public @NotNull AccountPool pool(@NotNull Collection<String> accountIds) { return engine.accounts().pool(accountIds); }

	@Override
	public @NotNull AccountPool pool(@NotNull String poolName) { return engine.accounts().pool(poolName); }

	@Override
	public @NotNull SimulatedPlayer create(@NotNull String name) {
		return create(PlayerOptions.builder().name(name).build());
	}

	/**
	 * Creates a player signed in with a leased account. The leased account belongs to one protocol
	 * library, so the player selects that library, whatever the options, scenario or engine declare; any other
	 * library would sign it in with a different account stored under the same ID.
	 *
	 * @param options player options with a leased login
	 * @param lease unclaimed lease whose account the player signs in with
	 * @return created player, which returns the lease when it is destroyed
	 * @throws ScenarioValidationException when the player cannot be created, for example because the leased
	 * account's library has no permitted, launchable release for the player's Minecraft version; the lease is
	 * returned
	 */
	@Override
	public synchronized @NotNull SimulatedPlayer create(@NotNull PlayerOptions options, @NotNull AccountLease lease) {
		return creation.create(options, lease);
	}

	@Override
	public synchronized @NotNull SimulatedPlayer create(@NotNull PlayerOptions options) {
		return creation.create(options);
	}

	@Override
	public @NotNull Collection<SimulatedPlayer> all() {
		return online.all();
	}

	@Override
	public @NotNull SimulatedPlayer get(@NotNull String name) {
		return online.get(name);
	}

	@Override
	public synchronized void destroyAll() {
		online.destroyAll();
	}

	/**
	 * Prevents further creation, destroys every remaining player and closes the libraries they used.
	 */
	@Override
	public synchronized void close() {
		if (!online.close()) return;

		Throwable failure = CleanupFailures.attempt(this::destroyAll, null);
		failure = CleanupFailures.attempt(libraries::close, failure);
		failure = CleanupFailures.attempt(() -> engine.onClosed().accept(this), failure);
		CleanupFailures.rethrow(failure);
	}
}
