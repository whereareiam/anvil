package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.session;

import com.github.steveice10.mc.protocol.MinecraftProtocol;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.packet.Packet;
import com.github.steveice10.packetlib.tcp.TcpClientSession;
import io.netty.channel.ChannelHandlerContext;
import me.whereareiam.anvil.edition.java.protocol.connection.type.ConnectionState;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.netty.LastWords;
import me.whereareiam.anvil.player.library.mcprotocol.netty.ReceivedFrames;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A packetlib 2.0 TCP client session that hands each packet it receives to its listener through {@link ReceivedFrames},
 * translated and, while the listener wants frames, as its frame. Packetlib 2.0 keeps the session's channel to itself,
 * so the session puts the handlers into its pipeline when the channel becomes active, before any packet arrives.
 */
public final class FramedClientSession extends TcpClientSession {
	private static final String ANY_ADDRESS = "0.0.0.0";
	private static final int ANY_PORT = 0;

	private final ReceivedFrames<Session, Packet> frames;

	/**
	 * Creates a session that connects to the connection's listener from its source address, or from any local address,
	 * which is what packetlib binds when a session names none.
	 *
	 * @param connection where the session connects and the local address it binds
	 * @param protocol the session's protocol
	 * @param listener the session's listener
	 * @param packets the session's translations
	 */
	public FramedClientSession(
			@NotNull ClientConnection connection,
			@NotNull MinecraftProtocol protocol,
			@NotNull ClientListener<? super Session> listener,
			@NotNull PacketTable<Packet> packets
	) {
		super(connection.host(), connection.port(), bindAddress(connection), ANY_PORT, protocol);
		this.frames = frames(protocol, listener, packets);
	}

	@Override
	public void channelActive(ChannelHandlerContext context) throws Exception {
		LastWords.await(context.channel());
		frames.install(context.pipeline());
		super.channelActive(context);
	}

	@Override
	public void exceptionCaught(@Nullable ChannelHandlerContext context, Throwable failure) {
		if (LastWords.outlive(context, failure)) return;

		super.exceptionCaught(context, failure);
	}

	private ReceivedFrames<Session, Packet> frames(
			MinecraftProtocol protocol,
			ClientListener<? super Session> listener,
			PacketTable<Packet> packets
	) {
		TeleportAnswer teleports = new TeleportAnswer(listener);
		return new ReceivedFrames<>(this, Packet.class, packets, listener, () -> state(protocol), teleports);
	}

	/**
	 * The state the release reads the next packet in; releases before Minecraft 1.20.2 have no configuration.
	 */
	private static @Nullable ConnectionState state(MinecraftProtocol protocol) {
		return switch (protocol.getSubProtocol()) {
			case LOGIN -> ConnectionState.LOGIN;
			case GAME -> ConnectionState.PLAY;
			default -> null;
		};
	}

	private static String bindAddress(ClientConnection connection) {
		String source = connection.sourceAddress();
		return source == null ? ANY_ADDRESS : source;
	}
}
