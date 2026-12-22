package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.library.mcprotocol.client.SessionServerJoin;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.auth.SessionService;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URI;

/**
 * Reports a login to the session server a scenario chose; MCProtocolLib's own service only addresses Mojang. Every
 * release from 1.21 on keeps the service this extends.
 */
@RequiredArgsConstructor
public final class RedirectedSessionService extends SessionService {
	private final @NotNull URI sessionServer;

	/**
	 * Reports the login to the session server.
	 */
	@Override
	public void joinServer(GameProfile profile, String authenticationToken, String serverId) throws IOException {
		SessionServerJoin.report(sessionServer, authenticationToken, profile.getId(), serverId);
	}
}
