package me.whereareiam.anvil.environment.yggdrasil;

import me.whereareiam.anvil.api.model.player.SessionIdentity;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.UUID;

/**
 * A test-only server for Yggdrasil, the protocol behind online-mode logins: the session server that verifies a
 * login, and the profile lookup that tells whether a username belongs to a paid account. A test registers the
 * profiles that exist, so online-mode behavior is tested without a real account and without Mojang.
 *
 * <p>It is one server a process's {@code sessionServer} and a player's {@code SessionIdentity} can name; any other
 * Yggdrasil-compatible server serves them equally. The mock runs in the calling JVM. Start it before declaring
 * the scenario, because the scenario names its address, and close it when the tests that use it are done:</p>
 *
 * <pre>{@code
 * try (YggdrasilMock yggdrasil = YggdrasilMock.start()) {
 *     MinecraftProxy proxy = MinecraftProxy.builder()
 *             .name("proxy")
 *             .platform(Platforms.VELOCITY)
 *             .onlineMode(true)
 *             .sessionServer(yggdrasil.sessionServer())
 *             .build();
 *     SessionIdentity alice = yggdrasil.register("Alice");
 *     // start the scenario, then:
 *     // players.create(PlayerOptions.builder().name("Alice")
 *     //         .login(PlayerLogin.session(AuthenticationMode.ONLINE, alice)).build());
 * }
 * }</pre>
 *
 * <p>It answers {@code GET /users/profiles/minecraft/<username>}, {@code POST /session/minecraft/join} and
 * {@code GET /session/minecraft/hasJoined} the way Mojang does for the cases a login meets. It signs nothing,
 * serves no skins and must never be reachable from outside the test machine.</p>
 */
public final class YggdrasilMock implements AutoCloseable {
	private final YggdrasilAccounts accounts = new YggdrasilAccounts();
	private final YggdrasilEndpoints endpoints;

	private YggdrasilMock(InetSocketAddress address) throws IOException {
		endpoints = new YggdrasilEndpoints(address, accounts);
	}

	/**
	 * Starts the mock on a free loopback port.
	 *
	 * @return running mock, owned by the caller
	 */
	public static @NotNull YggdrasilMock start() {
		return start(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
	}

	/**
	 * Starts the mock on a chosen address, for example one that processes in containers can reach.
	 * Bind beyond loopback only on a network you trust: the mock accepts every registered profile's token.
	 *
	 * @param address address and port to listen on; port zero selects a free port
	 * @return running mock, owned by the caller
	 */
	public static @NotNull YggdrasilMock start(@NotNull InetSocketAddress address) {
		try {
			return new YggdrasilMock(address);
		} catch (IOException exception) {
			throw new UncheckedIOException("Could not start the Yggdrasil mock on " + address, exception);
		}
	}

	/**
	 * Returns the session server address to declare on processes and that registered identities carry.
	 *
	 * @return base address of the {@code join} and {@code hasJoined} endpoints
	 */
	public @NotNull URI sessionServer() {
		return endpoints.sessionServer();
	}

	/**
	 * Returns the profile lookup address; append a username to ask whether it is a paid account.
	 *
	 * @return address ending in a slash, answering 200 for a registered username and 404 otherwise
	 */
	public @NotNull URI profileLookup() {
		return endpoints.profileLookup();
	}

	/**
	 * Registers a paid account with a random identity.
	 *
	 * @param username profile name, matched without regard to letter case
	 * @return identity a player signs in with
	 */
	public @NotNull SessionIdentity register(@NotNull String username) {
		return register(username, UUID.randomUUID());
	}

	/**
	 * Registers a paid account, replacing an account already registered under the username.
	 *
	 * @param username profile name, matched without regard to letter case
	 * @param uniqueId profile identity
	 * @return identity a player signs in with
	 */
	public @NotNull SessionIdentity register(@NotNull String username, @NotNull UUID uniqueId) {
		return accounts.register(username, uniqueId, sessionServer());
	}

	/**
	 * Changes a registered account's profile name, as a Mojang name change does: the account keeps its identity
	 * and access token, the profile lookup and login verification answer only to the new name, and a player signs
	 * in as the new name with the returned identity. A change of letter case alone is a rename too.
	 *
	 * <pre>{@code
	 * SessionIdentity alice = yggdrasil.register("Alice");
	 * SessionIdentity alicia = yggdrasil.rename(alice.uniqueId(), "Alicia");
	 * }</pre>
	 *
	 * @param uniqueId identity of the registered account
	 * @param username new profile name, matched without regard to letter case
	 * @return identity a player signs in with under the new name
	 * @throws IllegalArgumentException when no account has the identity, or another account has the name
	 */
	public @NotNull SessionIdentity rename(@NotNull UUID uniqueId, @NotNull String username) {
		return accounts.rename(uniqueId, username);
	}

	/**
	 * Makes every endpoint fail with a server error, as during an outage, or work again.
	 *
	 * @param available false to simulate the outage
	 */
	public void available(boolean available) {
		endpoints.available(available);
	}

	/**
	 * Forgets every registered account and reported login and ends a simulated outage.
	 */
	public void reset() {
		accounts.reset();
		endpoints.available(true);
	}

	/**
	 * Stops the mock. Requests in progress are abandoned.
	 */
	@Override
	public void close() {
		endpoints.close();
	}
}
