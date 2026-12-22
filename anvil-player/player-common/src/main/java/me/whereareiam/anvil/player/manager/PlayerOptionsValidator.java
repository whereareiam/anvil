package me.whereareiam.anvil.player.manager;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.api.player.account.model.AuthenticationAccount;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.player.model.PlayerLogin;
import me.whereareiam.anvil.api.player.model.SessionIdentity;
import me.whereareiam.anvil.api.player.type.AuthenticationMode;
import me.whereareiam.anvil.api.player.type.ClientLoader;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.library.type.ProtocolFeature;
import me.whereareiam.anvil.player.library.ProtocolLibrarySelector.Selection;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Refuses a player whose options its target, its account or its selected release cannot serve, before it connects.
 */
@RequiredArgsConstructor
final class PlayerOptionsValidator {
	/**
	 * Shape of the game's language codes, such as {@code en_us}, {@code zlm_arab} or {@code tok}, within the 16
	 * characters the client information carries.
	 */
	private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z]{2,8}(_[a-z]{2,7})?");

	private final @NotNull AccountManager accounts;

	void validateOptions(@NotNull PlayerOptions options) {
		if (options.name().isBlank()) throw new IllegalArgumentException("Simulated player name must not be blank");
		if (!LANGUAGE_CODE.matcher(options.language()).matches())
			throw new ScenarioValidationException("Player '" + options.name() + "' declares the language '"
					+ options.language() + "'; a Minecraft language code has lowercase letters with an optional "
					+ "region, such as ru_ru");
	}

	/**
	 * A process declares how it authenticates, so a login it would refuse fails before the player connects.
	 */
	void validateProcessAuthentication(@NotNull PlayerOptions options, @NotNull MinecraftProcess target) {
		PlayerLogin login = options.login();
		if (login.authentication() == AuthenticationMode.OFFLINE && target.onlineMode())
			throw new ScenarioValidationException("Offline player '" + options.name()
					+ "' cannot join online-mode process '" + target.name() + "'");
		if (!login.authentication().usesAccount()) return;
		if (login.authentication() == AuthenticationMode.ONLINE && !target.onlineMode())
			throw new ScenarioValidationException("Online player '" + options.name()
					+ "' requires an online-mode entrypoint; use AuthenticationMode.ON_REQUEST when a plugin of an "
					+ "offline-mode entrypoint requests authentication itself");
		if (login.sessionIdentity() != null)
			validateSessionIdentity(options, login.sessionIdentity(), target);
	}

	/**
	 * A login with an account needs that account in the player's selected library, and a release that signs in.
	 * A session identity names its own session server and needs no stored account.
	 */
	void validateAccount(@NotNull PlayerOptions options, @NotNull Selection selection, @NotNull MinecraftVersion version) {
		PlayerLogin login = options.login();
		if (!login.authentication().usesAccount()) return;
		if (login.sessionIdentity() != null) return;

		// Account IDs are library-local: the player needs the account its selected library stores under that ID.
		String accountId = login.accountId();
		List<String> owners = accounts.list().stream()
				.filter(candidate -> candidate.accountId().equals(accountId))
				.map(AuthenticationAccount::libraryId)
				.toList();
		if (owners.isEmpty()) throw new ScenarioValidationException("Authenticated account '" + accountId + "' is not available");
		if (!owners.contains(selection.library()))
			throw new ScenarioValidationException("Authenticated account '" + accountId
					+ "' is not stored by protocol library '" + selection.library() + "' selected for player '"
					+ options.name() + "'; it is stored by " + owners);
		if (!selection.release().features().contains(ProtocolFeature.ONLINE_AUTHENTICATION))
			throw new ScenarioValidationException("Protocol library '" + selection.library()
					+ "' does not support online authentication for client version '" + version + "'");
	}

	/**
	 * Refuses a NeoForge client on a release whose client cannot present itself as NeoForge.
	 */
	void validateClient(@NotNull PlayerOptions options, @NotNull Selection selection, @NotNull MinecraftVersion version) {
		if (options.client().loader() != ClientLoader.NEOFORGE) return;
		if (selection.release().features().contains(ProtocolFeature.NEOFORGE_CLIENT)) return;

		throw new ScenarioValidationException("Player '" + options.name() + "' declares a NeoForge client, which protocol "
				+ "library '" + selection.library() + "' does not offer for client version '" + version + "'");
	}

	/**
	 * A session identity is only verifiable by the session server it names, so the process the player joins
	 * must verify against that same server; Mojang would refuse it.
	 */
	private void validateSessionIdentity(PlayerOptions options, SessionIdentity identity, MinecraftProcess target) {
		URI sessionServer = identity.sessionServer();
		if (!sessionServer.equals(target.sessionServer()))
			throw new ScenarioValidationException("Player '" + options.name() + "' is verified by session server "
					+ sessionServer + ", but process '" + target.name() + "' verifies logins against "
					+ (target.sessionServer() == null ? "Mojang" : target.sessionServer())
					+ "; declare the same sessionServer on the process");
	}
}
