package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session;

import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.session.ClientSessions;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session.RedirectedSessionService;
import me.whereareiam.anvil.player.library.mcprotocol.netty.PacketAnswers;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.event.session.SessionListener;
import org.geysermc.mcprotocollib.network.factory.ClientNetworkSessionFactory;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.MinecraftConstants;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.function.Function;

/**
 * Sessions of the MCProtocolLib releases from 1.21.11 on: client sessions from the network session factory with
 * built-in profiles. The handshake announces a virtual host through the client-host flag, and the session binds the
 * source address as its bind socket address; the factory's {@code setBindAddress} is avoided because it replaces the
 * remote address instead. How a client accepts a teleport and answers a swing changed in Minecraft 26.3, so each
 * segment's adapter hands over its release's {@code ReleaseAnswers}, which answer each packet before it is delivered.
 * The session's {@link ClientProtocol} starts its configuration.
 */
public final class NetworkClientSessions implements ClientSessions<ClientSession> {
	private static final int ANY_PORT = 0;

	private final @NotNull ComponentTranslator text;
	private final @NotNull Function<ClientListener<? super ClientSession>, Answers> answers;

	/**
	 * Creates the sessions of a release.
	 *
	 * @param text translates the release's text components
	 * @param answers creates, for one session's listener, the answers of the release's own packets, which report its
	 * teleports to that listener; each session's {@code ReceivedFrames} let them answer every packet before it is
	 * delivered, and the session tells them of every packet it sends
	 * @param <A> the release's answers
	 */
	public <A extends SessionListener & PacketAnswers<ClientSession, Packet>> NetworkClientSessions(
			@NotNull ComponentTranslator text,
			@NotNull Function<ClientListener<? super ClientSession>, A> answers
	) {
		this.text = text;
		this.answers = listener -> {
			A created = answers.apply(listener);
			return new Answers(created, created);
		};
	}

	@Override
	public @NotNull Class<ClientSession> type() {
		return ClientSession.class;
	}

	@Override
	public @NotNull ClientSession open(
			@NotNull ClientLogin login,
			@NotNull ClientListener<? super ClientSession> listener,
			@NotNull PacketTable<Packet> packets
	) {
		ClientCredentials credentials = login.credentials();
		ClientConnection connection = login.connection();

		InetSocketAddress source = connection.sourceAddress() == null
				? null
				: new InetSocketAddress(connection.sourceAddress(), ANY_PORT);
		ClientSession session = ClientNetworkSessionFactory.factory()
				.setAddress(connection.host(), connection.port())
				.setBindSocketAddress(source)
				.setProtocol(new ClientProtocol(login))
				.create();
		if (connection.virtualHost() != null)
			session.setFlag(MinecraftConstants.CLIENT_HOST, connection.virtualHost());
		if (credentials != null && credentials.sessionServer() != null)
			session.setFlag(MinecraftConstants.SESSION_SERVICE_KEY,
					new RedirectedSessionService(credentials.sessionServer()));

		Answers release = answers.apply(listener);
		session.addListener(release.sent());
		session.addListener(new ClientPacketListener(session, listener, packets, text, release.received()));

		return session;
	}

	@Override
	public void connect(@NotNull ClientSession session) {
		session.connect(true);
	}

	/**
	 * The release's answers of one session, as the listener the session tells of the packets it sends and as the
	 * answers its {@code ReceivedFrames} give every packet it receives.
	 */
	private record Answers(@NotNull SessionListener sent, @NotNull PacketAnswers<ClientSession, Packet> received) {
	}
}
