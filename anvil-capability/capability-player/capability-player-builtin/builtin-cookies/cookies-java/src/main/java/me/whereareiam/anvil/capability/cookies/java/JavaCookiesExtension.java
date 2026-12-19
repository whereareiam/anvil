package me.whereareiam.anvil.capability.cookies.java;

import me.whereareiam.anvil.capability.cookies.channel.CookiesChannel;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ClientboundCookieRequest;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ClientboundStoreCookie;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ServerboundCookieResponse;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Installs the built-in cookies capability for players that speak the Java Edition protocol: it keeps the cookies of
 * each of a player's connections, answers every cookie request of the current one on the packet thread before the
 * next packet is read, and registers the operations through which the test gives and takes away cookies. Releases
 * before Minecraft 1.20.5 have no cookies, so the worker reports the capability unavailable for them.
 */
public final class JavaCookiesExtension implements WorkerExtension<NoNativeSession> {
	private static final String FEATURE = "cookies";
	private static final List<Class<? extends JavaPacket>> PACKETS = List.of(
			ClientboundCookieRequest.class,
			ClientboundStoreCookie.class,
			ServerboundCookieResponse.class
	);

	@Override
	public @NotNull String id() {
		return CookiesChannel.ID;
	}

	@Override
	public @NotNull Class<NoNativeSession> nativeSessionType() {
		return NoNativeSession.class;
	}

	/**
	 * Installs the cookies operations and the cookie packet listeners for one player.
	 *
	 * @throws ProtocolUnavailableException when the player does not speak the Java Edition protocol or its release
	 * has no cookies
	 */
	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext<NoNativeSession> player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		protocol.require(FEATURE, PACKETS);

		ClientCookies cookies = new ClientCookies(player);
		operations.register(CookiesChannel.STORE, stored -> cookies.store(stored.key(), stored.payload()));
		operations.register(CookiesChannel.REMOVE, key -> cookies.remove(key.key()));

		Subscription connections = player.bindConnection(() -> {
			cookies.opened();
			return cookies::ended;
		});
		Subscription binding = Subscription.all(
				protocol.listen(ClientboundCookieRequest.class, request -> protocol.send(
						new ServerboundCookieResponse(request.key(), cookies.requested(request.key())))),
				protocol.listen(ClientboundStoreCookie.class, store ->
						cookies.serverStored(store.key(), store.payload())),
				connections
		);

		return binding::close;
	}
}
