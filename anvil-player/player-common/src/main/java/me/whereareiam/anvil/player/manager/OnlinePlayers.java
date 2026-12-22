package me.whereareiam.anvil.player.manager;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.player.CleanupFailures;
import me.whereareiam.anvil.player.account.AccountReservations;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The players of one scenario that exist, how each returns the account it holds to the engine, and whether the
 * scenario still admits players.
 */
@RequiredArgsConstructor
final class OnlinePlayers {
	private final @NotNull String scenario;
	private final @NotNull AccountReservations reservations;
	private final Map<String, SimulatedPlayer> players = new ConcurrentHashMap<>();
	// Returns each online player's account to the engine: closes a claimed pool lease or unreserves a
	// directly selected account. Destruction runs them on the destroying thread without the manager lock,
	// so a destroy callback can never wait behind a create blocked on its library.
	private final Map<String, Runnable> accountReturns = new ConcurrentHashMap<>();
	private boolean closed;

	/**
	 * Refuses every later player once the scenario closed.
	 */
	void requireOpen() {
		if (closed) throw new IllegalStateException("Anvil scenario '" + scenario + "' is closed");
	}

	/**
	 * Refuses every later player.
	 *
	 * @return whether this call closed the scenario's players, false when they were already closed
	 */
	boolean close() {
		if (closed) return false;

		closed = true;
		return true;
	}

	void requireAbsent(@NotNull String name) {
		if (players.containsKey(name)) throw new IllegalArgumentException("Simulated player '" + name + "' already exists");
	}

	/**
	 * Records how a player about to be created returns its lease, before it exists, so a player destroyed
	 * immediately still returns it.
	 *
	 * @return false when a player of that name already holds an account
	 */
	boolean holdLease(@NotNull String name, @NotNull Runnable returnLease) {
		return accountReturns.putIfAbsent(name, returnLease) == null;
	}

	/**
	 * Forgets the lease of a player that could not be created.
	 */
	void releaseLease(@NotNull String name, @NotNull Runnable returnLease) {
		accountReturns.remove(name, returnLease);
	}

	/**
	 * Reserves an online account selected by ID rather than through a lease, which already holds it.
	 *
	 * @return the action that unreserves the account, or null when nothing was reserved here
	 */
	@Nullable Runnable reserveDirectly(@NotNull PlayerOptions options) {
		String accountId = options.login().accountId();
		if (accountId == null) return null;
		if (accountReturns.containsKey(options.name())) return null;

		if (!reservations.reserve(accountId))
			throw new ScenarioValidationException("Authenticated account '" + accountId + "' is already in use");

		Runnable unreserve = () -> reservations.unreserve(accountId);
		accountReturns.put(options.name(), unreserve);

		return unreserve;
	}

	/**
	 * Returns an account reserved directly for a player that could not be created, unless nothing was reserved.
	 */
	void returnDirectly(@NotNull String name, @Nullable Runnable directReturn) {
		if (directReturn != null && accountReturns.remove(name, directReturn)) directReturn.run();
	}

	void add(@NotNull String name, @NotNull SimulatedPlayer player) {
		players.put(name, player);
	}

	/**
	 * Forgets a destroyed player and returns the account it held.
	 */
	void forget(@NotNull String name, @NotNull SimulatedPlayer destroyed) {
		players.remove(name, destroyed);
		Runnable accountReturn = accountReturns.remove(name);
		if (accountReturn != null) accountReturn.run();
	}

	@NotNull Collection<SimulatedPlayer> all() {
		return Collections.unmodifiableCollection(new ArrayList<>(players.values()));
	}

	@NotNull SimulatedPlayer get(@NotNull String name) {
		SimulatedPlayer player = players.get(name);
		if (player == null) throw new NoSuchElementException("Unknown simulated player '" + name + "'. Available: " + players.keySet());
		return player;
	}

	/**
	 * Destroys every player and returns every account, reporting the first failure.
	 */
	void destroyAll() {
		Throwable failure = null;
		for (SimulatedPlayer player : all()) failure = CleanupFailures.attempt(player::destroy, failure);

		players.clear();
		for (Runnable accountReturn : List.copyOf(accountReturns.values()))
			failure = CleanupFailures.attempt(accountReturn, failure);
		accountReturns.clear();
		CleanupFailures.rethrow(failure);
	}
}
