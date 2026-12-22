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
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.connection.GameConnectionResolver;
import me.whereareiam.anvil.player.manager.model.PlayerEngine;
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
	private final @NotNull OnlinePlayers online;
	private final @NotNull PlayerCreation creation;

	/**
	 * Creates the player manager of one scenario.
	 *
	 * @param scenario prepared scenario
	 * @param processes scenario processes resolved at player creation
	 * @param composer scenario-bound player composition
	 * @param sourceAddressesPreserved whether the scenario's processes see a game connection's own source address
	 * @param engine what every scenario's manager of the engine shares
	 */
	public RunningPlayerManager(
			@NotNull AnvilScenario scenario,
			@NotNull ScenarioProcesses processes,
			@NotNull ProtocolPlayerComposer composer,
			boolean sourceAddressesPreserved,
			@NotNull PlayerEngine engine
	) {
		this.engine = engine;
		this.online = new OnlinePlayers(scenario.name(), engine.reservations());
		this.creation = new PlayerCreation(
				scenario,
				engine,
				processes,
				composer,
				new PlayerTargets(scenario),
				new PlayerOptionsValidator(engine.accounts()),
				new GameConnectionResolver(engine.remoteAddresses(), sourceAddressesPreserved),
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
	 * Prevents further creation and destroys every remaining player.
	 */
	@Override
	public synchronized void close() {
		if (!online.close()) return;

		try {
			destroyAll();
		} finally {
			engine.onClosed().accept(this);
		}
	}
}
