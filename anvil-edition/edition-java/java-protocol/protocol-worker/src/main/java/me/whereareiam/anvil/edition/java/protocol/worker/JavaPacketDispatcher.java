package me.whereareiam.anvil.edition.java.protocol.worker;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.JavaWorld;
import me.whereareiam.anvil.edition.java.protocol.connection.type.ConnectionState;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundFrame;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPackets;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * One worker player's Java Edition protocol over a library's {@link JavaConnection}: it hands the packets the library
 * delivers to their listeners, sends packets through the connection and then hands each sent packet to the listeners
 * of sent packets. The connection refuses a packet its release cannot send; a listener of a packet the release never
 * carries is refused here, since no delivered packet would tell. Every delivered packet first updates the player's
 * {@link JavaWorld}, which {@link #world()} hands out.
 *
 * <p>A library asks {@link #wants(Class)} before it decodes a packet that is costly to decode, such as a chunk column,
 * and skips it while nothing wants it. While a frame listener exists, {@link #wantsFrames()} tells a library that hands
 * over frames to deliver each packet it receives as its frame, which the dispatcher names by the player's protocol from
 * Anvil's packet data, and every packet the protocol models is wanted except the
 * {@linkplain ClientboundPackets#isCostly costly} ones, which only a listener of their class, {@link #want(Class)} or
 * the player's world wants, so only then does their frame carry their value.</p>
 *
 * <pre>{@code
 * JavaPacketDispatcher protocol = new JavaPacketDispatcher(LIBRARY_ID, release.protocolNumber(), connection);
 * ...
 * if (protocol.wantsFrames()) protocol.deliver(state, packetId, payload, translated);
 * else if (translated != null) protocol.deliver(translated); // for each packet the player's connection receives
 * protocol.disconnected(); // once the player's connection closed
 * }</pre>
 */
public final class JavaPacketDispatcher implements JavaProtocol {
	private final @NotNull String libraryId;
	private final int protocolNumber;
	private final @NotNull JavaConnection connection;
	private final PacketListeners received = new PacketListeners();
	private final PacketListeners sent = new PacketListeners();
	private final @NotNull FrameListeners frames;
	private final Map<Class<?>, List<Want>> wanted = new ConcurrentHashMap<>();
	private final JavaWorldStore world = new JavaWorldStore();

	/**
	 * Creates the protocol of one player.
	 *
	 * @param libraryId the ID of the player's protocol library, which refusals name
	 * @param protocolNumber the number of the protocol the player's release speaks
	 * @param connection what the library supplies
	 */
	public JavaPacketDispatcher(@NotNull String libraryId, int protocolNumber, @NotNull JavaConnection connection) {
		this.libraryId = libraryId;
		this.protocolNumber = protocolNumber;
		this.connection = connection;
		this.frames = new FrameListeners(protocolNumber);
	}

	@Override
	public <P extends ClientboundPacket> @NotNull Subscription listen(
			@NotNull Class<P> type,
			@NotNull Consumer<? super P> listener
	) {
		return subscribe(received, type, listener);
	}

	@Override
	public boolean handsOverFrames() {
		return connection.handsOverFrames();
	}

	@Override
	public @NotNull Subscription listenFrames(@NotNull Consumer<? super ClientboundFrame> listener) {
		if (!connection.handsOverFrames())
			throw new ProtocolUnavailableException("the " + libraryId + " library does not hand over the frames its "
					+ "players receive");

		return frames.add(listener);
	}

	@Override
	public @NotNull Subscription want(@NotNull Class<? extends ClientboundPacket> type) {
		if (!connection.supports(type))
			throw new ProtocolUnavailableException("the loaded " + libraryId + " release does not carry "
					+ type.getName());

		Want want = new Want(wanted.computeIfAbsent(type, ignored -> new CopyOnWriteArrayList<>()));
		want.wants.add(want);

		return want;
	}

	@Override
	public void send(@NotNull ServerboundPacket packet) {
		connection.send(packet);
		sent.handOut(packet);
	}

	@Override
	public <P extends ServerboundPacket> @NotNull Subscription listenSent(
			@NotNull Class<P> type,
			@NotNull Consumer<? super P> listener
	) {
		return subscribe(sent, type, listener);
	}

	@Override
	public boolean supports(@NotNull Class<? extends JavaPacket> type) {
		return connection.supports(type);
	}

	@Override
	public int protocolNumber() {
		return protocolNumber;
	}

	@Override
	public @NotNull JavaWorld world() {
		world.storeChunks();
		return world;
	}

	/**
	 * Tells whether anything wants the packets of a class: a listener of the class, {@link #want(Class)}, the player's
	 * world, which wants the packets of its chunks once something asked for it, or a frame listener, which wants the
	 * value of every packet that is not {@linkplain ClientboundPackets#isCostly costly}.
	 *
	 * @param type packet class
	 * @return whether a packet of the class should be decoded and delivered
	 */
	public boolean wants(@NotNull Class<? extends ClientboundPacket> type) {
		if (world.wants(type) || received.listens(type) || present(wanted.get(type))) return true;

		return wantsFrames() && !ClientboundPackets.isCostly(type);
	}

	private static boolean present(@Nullable List<?> entries) {
		return entries != null && !entries.isEmpty();
	}

	/**
	 * Hands a packet of the player's current connection to the listeners of its class, once the player's world
	 * applied it. A failing listener is reported on standard error and does not keep the packet from the others.
	 *
	 * @param packet received packet
	 */
	public void deliver(@NotNull ClientboundPacket packet) {
		world.apply(packet);
		received.handOut(packet);
	}

	/**
	 * Tells whether a frame listener exists, so a library that hands over frames delivers each packet it receives
	 * through {@link #deliver(ConnectionState, int, byte[], ClientboundPacket)}.
	 *
	 * @return whether frames are wanted
	 */
	public boolean wantsFrames() {
		return frames.wanted();
	}

	/**
	 * Hands a packet of the player's current connection over as its frame: its value, when the protocol models the
	 * packet, to the player's world and the listeners of its class as {@link #deliver(ClientboundPacket)} does, and
	 * then the frame, named by the player's protocol, to the frame listeners. A failing listener is reported on standard
	 * error and does not keep the frame from the others.
	 *
	 * @param state the connection's state when the packet arrived
	 * @param id the packet's ID on the wire
	 * @param payload the packet's bytes after its ID, decrypted and decompressed
	 * @param packet the packet's value, or {@code null} when the release does not translate the packet
	 */
	public void deliver(
			@NotNull ConnectionState state,
			int id,
			byte @NotNull [] payload,
			@Nullable ClientboundPacket packet
	) {
		if (packet != null) deliver(packet);
		frames.handOut(state, id, payload, packet);
	}

	/**
	 * Tells that the player's current connection closed, so the player's world forgets its level and its chunks.
	 */
	public void disconnected() {
		world.clear();
	}

	/**
	 * Returns a view of this protocol that reports each subscription it creates, for the worker to release the
	 * listeners of an extension whose binding failed.
	 *
	 * @param track receives every subscription the view creates
	 * @return the scoped view
	 */
	public @NotNull JavaProtocol scoped(@NotNull Consumer<Subscription> track) {
		return new ScopedJavaProtocol(this, track);
	}

	private <P extends JavaPacket> Subscription subscribe(
			PacketListeners table,
			Class<P> type,
			Consumer<? super P> listener
	) {
		if (!connection.supports(type))
			throw new ProtocolUnavailableException("the loaded " + libraryId + " release does not carry "
					+ type.getName());

		return table.add(type, listener);
	}

	/**
	 * One open {@link #want(Class)}, which wants its class while it is listed among the class's wants.
	 */
	@RequiredArgsConstructor
	private static final class Want implements Subscription {
		private final @NotNull List<Want> wants;

		@Override
		public void close() {
			wants.remove(this);
		}
	}
}
