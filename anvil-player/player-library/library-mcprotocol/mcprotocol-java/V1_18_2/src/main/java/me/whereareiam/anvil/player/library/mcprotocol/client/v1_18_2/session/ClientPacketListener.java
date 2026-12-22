package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.session;

import com.github.steveice10.mc.protocol.data.UnexpectedEncryptionException;
import com.github.steveice10.mc.protocol.data.game.entity.player.Animation;
import com.github.steveice10.mc.protocol.data.game.entity.player.Hand;
import com.github.steveice10.mc.protocol.data.game.entity.player.HandPreference;
import com.github.steveice10.mc.protocol.data.game.setting.ChatVisibility;
import com.github.steveice10.mc.protocol.data.game.setting.SkinPart;
import com.github.steveice10.mc.protocol.packet.handshake.serverbound.ClientIntentionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundDisconnectPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundPingPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.ClientboundAnimatePacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.ServerboundClientInformationPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.ServerboundCustomPayloadPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.ServerboundPongPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import com.github.steveice10.mc.protocol.packet.login.clientbound.ClientboundGameProfilePacket;
import com.github.steveice10.mc.protocol.packet.login.clientbound.ClientboundLoginDisconnectPacket;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.event.session.DisconnectedEvent;
import com.github.steveice10.packetlib.event.session.PacketSendingEvent;
import com.github.steveice10.packetlib.event.session.SessionAdapter;
import com.github.steveice10.packetlib.packet.Packet;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientBrand;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

/**
 * Answers the packets a client of the MCProtocolLib releases from 1.18.2 until 1.19.4 must answer on its own, each ping
 * with its pong as the vanilla client does, and reports login and disconnects with their reason flattened to plain
 * text; the session's {@link FramedClientSession} hands the packets themselves over, after its {@link TeleportAnswer}
 * has answered each teleport. The login reports the
 * profile the server granted in its login success, which arrives before the game starts. A vanilla client of these
 * releases answers the game's start with its client information followed by its {@link ClientBrand}, and swings back
 * the arm the server swings of the player's own entity. Each release's adapter reads the reason of a closed connection,
 * which packetlib turned from a string into a component.
 */
@RequiredArgsConstructor
public final class ClientPacketListener extends SessionAdapter {
	private final @NotNull ClientLogin login;
	private final @NotNull ClientListener<? super Session> listener;
	private final @NotNull Function<DisconnectedEvent, String> reasons;
	private final @NotNull ComponentTranslator text;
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
			case ClientboundAnimatePacket animation when animation.getEntityId() == entityId ->
					swingBack(session, animation.getAnimation());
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
		granted = ClientProfile.builder().name(success.getProfile().getName()).uniqueId(success.getProfile().getId()).build();
		listener.granted(session, granted);
	}

	private void startGame(Session session, ClientboundLoginPacket game) {
		entityId = game.getEntityId();
		session.send(new ServerboundClientInformationPacket(login.settings().locale(), login.settings().viewDistance(),
				ChatVisibility.FULL, true, Arrays.asList(SkinPart.values()), HandPreference.RIGHT_HAND, false, true));
		session.send(new ServerboundCustomPayloadPacket(ClientBrand.CHANNEL, ClientBrand.payload()));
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
	 * MCProtocolLib announces the host it connects to; packetlib lets a listener replace a packet before
	 * it is written, which announces the virtual host without changing where the session connects.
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
		listener.disconnected(event.getSession(), cause(event), reasons.apply(event));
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
