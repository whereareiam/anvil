package me.whereareiam.anvil.player.manager.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.player.account.AccountReservations;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import me.whereareiam.anvil.player.connection.RemoteAddressResolver;
import me.whereareiam.anvil.player.library.ProtocolLibrarySelector;
import me.whereareiam.anvil.player.library.ScenarioLibraries;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * What the player managers of every scenario of one engine share.
 */
@Value
@Builder
public class PlayerEngine {
	/**
	 * Selects the library and release of each player.
	 */
	@NotNull ProtocolLibrarySelector selector;

	/**
	 * Opens the libraries of one scenario, whose workers the given launcher starts; its manager closes them.
	 */
	@NotNull Function<ProtocolWorkerLauncher, ScenarioLibraries> libraries;

	/**
	 * The engine-wide account manager aggregating every installed library's accounts.
	 */
	@NotNull AccountManager accounts;

	/**
	 * Accounts in use by any scenario's player, through a pool or directly by ID.
	 */
	@NotNull AccountReservations reservations;

	/**
	 * Resolves the address the vanilla client connects to for a remote.
	 */
	@NotNull RemoteAddressResolver remoteAddresses;

	/**
	 * Told once when a manager closes, so the engine forgets it.
	 */
	@NotNull Consumer<PlayerManager> onClosed;
}
