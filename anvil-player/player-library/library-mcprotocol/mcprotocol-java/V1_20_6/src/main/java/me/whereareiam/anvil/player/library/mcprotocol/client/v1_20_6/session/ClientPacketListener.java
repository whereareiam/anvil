package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.ConfigurationStart;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.ChunkBatchPacing;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.event.session.DisconnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.PacketSendingEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.UnexpectedEncryptionException;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Animation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundDisconnectPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundPingPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundPongPacket;
import org.geysermc.mcprotocollib.protocol.packet.handshake.serverbound.ClientIntentionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAnimatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundChunkBatchFinishedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundChunkBatchStartPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundChunkBatchReceivedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundGameProfilePacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundLoginDisconnectPacket;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.function.Function;

/**
 * Answers the packets a client of the MCProtocolLib releases from 1.20.5 until 1.21.1 must answer on its own, among
 * them each chunk batch with the rate {@link ChunkBatchPacing} wants next, and reports login and disconnects with their
 * reason flattened to plain text. The login reports the profile the server granted in its login success, which arrives
 * before the game starts; each release's sessions read that profile, since MCProtocolLib 1.21 replaced mcauthlib's
 * profile with its own. The brand and the player's settings, its language among them, go out at the start of the
 * configuration through the release's {@link ConfigurationStart}. The session's {@link FramedClientSession} hands the
 * packets themselves over, after its {@link TeleportAnswer} has answered each teleport. Like the vanilla client, it
 * swings back the arm the server swings of the player's own entity.
 */
@RequiredArgsConstructor
public final class ClientPacketListener extends SessionAdapter {
	/**
	 * The login the listener answers for.
	 */
	private final @NotNull ClientLogin login;
	/**
	 * The receiver of the session's state.
	 */
	private final @NotNull ClientListener<? super Session> listener;
	/**
	 * Reads the profile a login success grants, in the release's own profile type.
	 */
	private final @NotNull Function<ClientboundGameProfilePacket, ClientProfile> profiles;
	/**
	 * Translates the release's text components.
	 */
	private final @NotNull ComponentTranslator text;
	/**
	 * Paces the chunk batches the session acknowledges, as the vanilla client does.
	 */
	private final ChunkBatchPacing chunkBatches = new ChunkBatchPacing();
	private volatile ClientProfile granted;
	/**
	 * The protocol ID of the player's own entity, which the game's start names before the server animates it.
	 */
	private volatile int entityId;

	@Override
	public void packetReceived(Session session, Packet packet) {
		switch (packet) {
			case ClientboundGameProfilePacket success -> granted(session, success);
			case ClientboundLoginPacket game -> startGame(session, game);
			case ClientboundChunkBatchStartPacket start -> chunkBatches.started();
			case ClientboundChunkBatchFinishedPacket finished ->
					session.send(new ServerboundChunkBatchReceivedPacket(chunkBatches.finished(finished.getBatchSize())));
			case ClientboundAnimatePacket animation when animation.getEntityId() == entityId ->
					swingBack(session, animation.getAnimation());
			// A vanilla client answers every ping; NeoForge waits for the answer to tell a vanilla client from a
			// modded one.
			case ClientboundPingPacket ping -> session.send(new ServerboundPongPacket(ping.getId()));
			case ClientboundDisconnectPacket disconnect ->
					listener.disconnected(session, DisconnectCause.SERVER, text.translate(disconnect.getReason()).plain());
			case ClientboundLoginDisconnectPacket disconnect ->
					listener.disconnected(session, DisconnectCause.SERVER, text.translate(disconnect.getReason()).plain());
			default -> {
			}
		}
	}

	private void granted(Session session, ClientboundGameProfilePacket success) {
		granted = profiles.apply(success);
		listener.granted(session, granted);
	}

	private void startGame(Session session, ClientboundLoginPacket game) {
		entityId = game.getEntityId();
		listener.loggedIn(session, Objects.requireNonNull(granted, "The server started the game before it granted a profile"));
	}

	/**
	 * Swings back the arm the server swings of the player's own entity, as the vanilla client's own swing does, which
	 * tells the server.
	 */
	private static void swingBack(Session session, Animation animation) {
		if (animation == Animation.SWING_ARM) session.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
		if (animation == Animation.SWING_OFFHAND) session.send(new ServerboundSwingPacket(Hand.OFF_HAND));
	}

	/**
	 * MCProtocolLib announces the host it connects to; the network layer lets a listener replace a packet
	 * before it is written, which announces the virtual host without changing where the session connects.
	 */
	@Override
	public void packetSending(PacketSendingEvent event) {
		Packet packet = event.getPacket();
		String virtualHost = login.connection().virtualHost();
		if (virtualHost != null && packet instanceof ClientIntentionPacket intention)
			event.setPacket(intention.withHostname(virtualHost));
	}

	@Override
	public void disconnected(DisconnectedEvent event) {
		String reason = event.getReason() == null ? "" : text.translate(event.getReason()).plain();
		listener.disconnected(event.getSession(), cause(event), reason);
	}

	/**
	 * A close caused by the library refusing an encryption request means that the server wanted online
	 * authentication from a client that signed in with no account.
	 */
	private static DisconnectCause cause(DisconnectedEvent event) {
		return event.getCause() instanceof UnexpectedEncryptionException
				? DisconnectCause.AUTHENTICATION_REQUIRED
				: DisconnectCause.CONNECTION_LOST;
	}
}
