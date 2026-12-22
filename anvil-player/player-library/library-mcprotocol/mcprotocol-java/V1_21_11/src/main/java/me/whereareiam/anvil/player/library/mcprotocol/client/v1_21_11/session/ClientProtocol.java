package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session;

import me.whereareiam.anvil.api.player.type.ClientLoader;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.KnownPacksAnswer;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.configuration.ClientConfiguration;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The protocol of a player's sessions of the MCProtocolLib releases from 1.21.11 on, built from the player's login.
 * MCProtocolLib hands each session that connects to its protocol, which adds the library's own listener: that listener
 * answers the login and switches the session from one phase to the next. The {@link ClientConfiguration} starts the
 * configuration once the library entered it, so it must see every packet after the library's listener, and the
 * protocol adds it right after, with the {@link KnownPacksAnswer} that names the vanilla data pack of the player's
 * Minecraft version.
 */
final class ClientProtocol extends MinecraftProtocol {
	private final String minecraftVersion;
	private final ClientSettings settings;
	private final ClientLoader loader;

	/**
	 * Creates the protocol of a player's sessions.
	 *
	 * @param login the player's login, whose profile and credentials the library logs in with
	 */
	ClientProtocol(@NotNull ClientLogin login) {
		super(profile(login.profile()), accessToken(login.credentials()));
		this.minecraftVersion = login.minecraftVersion();
		this.settings = login.settings();
		this.loader = login.client().loader();
	}

	@Override
	public void newClientSession(Session session) {
		super.newClientSession(session);
		session.addListener(new ClientConfiguration(settings, loader));
		KnownPacksAnswer.install(session, minecraftVersion);
	}

	private static GameProfile profile(ClientProfile profile) {
		return new GameProfile(profile.uniqueId(), profile.name());
	}

	private static @Nullable String accessToken(@Nullable ClientCredentials credentials) {
		return credentials == null ? null : credentials.accessToken();
	}
}
