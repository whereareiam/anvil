package me.whereareiam.anvil.player.manager;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.account.AccountPool.AccountLease;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.player.model.PlayerLogin;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.CleanupFailures;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.connection.GameConnectionResolver;
import me.whereareiam.anvil.player.library.ProtocolLibrarySelector.Selection;
import me.whereareiam.anvil.player.manager.model.PlayerEngine;
import org.jetbrains.annotations.NotNull;

/**
 * Creates a scenario's players: validates what a player declares against its target, selects its library and
 * release, connects it through that library and composes it, undoing what it acquired when a step fails.
 */
@RequiredArgsConstructor
final class PlayerCreation {
	private final @NotNull AnvilScenario scenario;
	private final @NotNull PlayerEngine engine;
	private final @NotNull ScenarioProcesses processes;
	private final @NotNull ProtocolPlayerComposer composer;
	private final @NotNull PlayerTargets targets;
	private final @NotNull PlayerOptionsValidator validator;
	private final @NotNull GameConnectionResolver connections;
	private final @NotNull OnlinePlayers online;

	/**
	 * Creates a player signed in with a leased account, which selects the leased account's library.
	 */
	@NotNull SimulatedPlayer create(@NotNull PlayerOptions options, @NotNull AccountLease lease) {
		String name = options.name();
		PlayerLogin login = options.login();
		if (!login.isLeased())
			throw new IllegalArgumentException("Player '" + name + "' declares a " + login.authentication()
					+ " login that takes no lease; declare PlayerLogin.leased(AuthenticationMode) to sign in with a leased account");
		if (!lease.claim())
			throw new IllegalStateException("Account lease for '" + lease.account().accountId() + "' is no longer available");

		Runnable returnLease = lease::close;
		if (!online.holdLease(name, returnLease)) {
			lease.close();
			throw new IllegalArgumentException("Simulated player '" + name + "' already exists");
		}

		return CleanupFailures.undoing(() -> {
			online.releaseLease(name, returnLease);
			lease.close();
		}, () -> create(options.toBuilder()
				.protocolLibrary(lease.account().libraryId())
				.login(PlayerLogin.account(login.authentication(), lease.account().accountId())).build()));
	}

	@NotNull SimulatedPlayer create(@NotNull PlayerOptions options) {
		online.requireOpen();
		online.requireAbsent(options.name());
		validator.validateOptions(options);

		String targetName = targets.targetName(options);
		if (options.login().isLeased())
			throw new ScenarioValidationException("Player '" + options.name() + "' declares a leased login; create it "
					+ "with PlayerManager.create(PlayerOptions, AccountLease)");

		RemoteEndpoint remote = targets.remote(targetName);
		if (remote != null) return joinRemote(options, remote);

		return joinProcess(options, targetName);
	}

	private SimulatedPlayer joinProcess(PlayerOptions options, String targetName) {
		MinecraftProcess target = targets.process(targetName);
		MinecraftVersion version = targets.version(options, target);
		Selection selection = engine.selector().select(options, scenario, version);
		validator.validateProcessAuthentication(options, target);
		validator.validateAccount(options, selection, version);
		validator.validateClient(options, selection, version);

		GameConnection connection = connections.process(options, processes.get(targetName));

		return connect(options, targetName, selection, version, connection);
	}

	/**
	 * A remote has no process: Anvil knows neither how it authenticates nor where it listens, so the player's own
	 * login decides how it signs in.
	 */
	private SimulatedPlayer joinRemote(PlayerOptions options, RemoteEndpoint remote) {
		MinecraftVersion version = targets.version(options, remote);
		Selection selection = engine.selector().select(options, scenario, version);
		validator.validateAccount(options, selection, version);
		validator.validateClient(options, selection, version);

		GameConnection connection = connections.remote(options, remote);

		return connect(options, remote.name(), selection, version, connection);
	}

	private SimulatedPlayer connect(
			PlayerOptions options,
			String targetName,
			Selection selection,
			MinecraftVersion version,
			GameConnection connection
	) {
		String name = options.name();
		ProtocolLibrary library = engine.libraries().apply(selection.library());
		Runnable directReturn = online.reserveDirectly(options);

		// Creation can fail after the account is marked in use, for example when a token refresh fails.
		SimulatedPlayer player = CleanupFailures.undoing(() -> online.returnDirectly(name, directReturn), () -> {
			ProtocolPlayer driven = library.create(PlayerRequest.builder()
					.name(name)
					.login(options.login())
					.clientVersion(version)
					.language(options.language())
					.client(options.client())
					.connection(connection)
					.build());
			return CleanupFailures.undoing(driven::destroy, () -> composer.compose(
					driven,
					options.connection().toBuilder().target(targetName).build(),
					options.metadata(),
					destroyed -> online.forget(name, destroyed)
			));
		});

		online.add(name, player);

		return player;
	}
}
