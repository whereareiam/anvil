package me.whereareiam.anvil.environment.yggdrasil;

import me.whereareiam.anvil.api.model.player.SessionIdentity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The accounts the mock knows: the registered profiles by name, matched without regard to letter case, and the logins
 * their clients reported and servers have yet to verify.
 */
final class YggdrasilAccounts {
	private final Map<String, SessionIdentity> profiles = new ConcurrentHashMap<>();
	private final Set<String> joins = ConcurrentHashMap.newKeySet();

	/**
	 * Registers a paid account, replacing an account already registered under the username.
	 *
	 * @param username profile name
	 * @param uniqueId profile identity
	 * @param sessionServer session server the identity names
	 * @return identity a player signs in with
	 */
	synchronized @NotNull SessionIdentity register(@NotNull String username, @NotNull UUID uniqueId, @NotNull URI sessionServer) {
		SessionIdentity identity = SessionIdentity.builder()
				.username(username)
				.uniqueId(uniqueId)
				.accessToken(UUID.randomUUID().toString())
				.sessionServer(sessionServer)
				.build();
		profiles.put(key(username), identity);

		return identity;
	}

	/**
	 * Changes a registered account's profile name, keeping its identity and access token.
	 *
	 * @param uniqueId identity of the registered account
	 * @param username new profile name
	 * @return identity a player signs in with under the new name
	 * @throws IllegalArgumentException when no account has the identity, or another account has the name
	 */
	synchronized @NotNull SessionIdentity rename(@NotNull UUID uniqueId, @NotNull String username) {
		SessionIdentity current = profiles.values().stream()
				.filter(profile -> profile.uniqueId().equals(uniqueId))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("No account is registered as " + uniqueId));
		SessionIdentity holder = profiles.get(key(username));
		if (holder != null && holder != current)
			throw new IllegalArgumentException("The name " + username + " belongs to the account " + holder.uniqueId());

		SessionIdentity renamed = SessionIdentity.builder()
				.username(username)
				.uniqueId(uniqueId)
				.accessToken(current.accessToken())
				.sessionServer(current.sessionServer())
				.build();
		profiles.remove(key(current.username()));
		profiles.put(key(username), renamed);

		return renamed;
	}

	/**
	 * Forgets every registered account and reported login.
	 */
	synchronized void reset() {
		profiles.clear();
		joins.clear();
	}

	/**
	 * Returns the account registered under a name.
	 *
	 * @param username profile name
	 * @return the account, or {@code null} when none has the name
	 */
	@Nullable
	SessionIdentity profile(@NotNull String username) {
		return profiles.get(key(username));
	}

	/**
	 * Records the login a client is about to complete; only the profile's own token may report it.
	 *
	 * @param selected the reporting profile's undashed identity
	 * @param accessToken the token the client presents
	 * @param serverId the server's login hash
	 * @return whether the login was recorded
	 */
	boolean join(@NotNull String selected, @NotNull String accessToken, @NotNull String serverId) {
		for (SessionIdentity profile : profiles.values()) {
			if (!undashed(profile.uniqueId()).equals(selected)) continue;
			if (!profile.accessToken().equals(accessToken)) return false;

			joins.add(login(profile, serverId));
			return true;
		}

		return false;
	}

	/**
	 * Verifies that the named player reported this login; each reported login verifies once.
	 *
	 * @param username the player's profile name
	 * @param serverId the server's login hash
	 * @return the verified account, or {@code null} when it reported no such login
	 */
	@Nullable
	SessionIdentity verify(@NotNull String username, @NotNull String serverId) {
		SessionIdentity profile = profiles.get(key(username));
		if (profile == null || !joins.remove(login(profile, serverId))) return null;

		return profile;
	}

	/**
	 * Writes a profile identity as Yggdrasil does, without dashes.
	 *
	 * @param uniqueId the identity
	 * @return its undashed form
	 */
	static @NotNull String undashed(@NotNull UUID uniqueId) {
		return uniqueId.toString().replace("-", "");
	}

	/**
	 * A reported login belongs to the account, not to its name, so it survives a rename until it is verified.
	 */
	private static String login(SessionIdentity profile, String serverId) {
		return undashed(profile.uniqueId()) + '\n' + serverId;
	}

	private static String key(String username) {
		return username.toLowerCase(Locale.ROOT);
	}
}
