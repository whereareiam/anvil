package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.netty.PacketAnswers;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Animation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAnimatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundPlayerLoadedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.jetbrains.annotations.NotNull;

/**
 * What a client of the MCProtocolLib releases from 1.21.11 until 26.2 answers on its own in packets that Minecraft
 * 26.3 changed. It reports each teleport, accepts it by its ID and announces that the player loaded. When the server
 * swings an arm of the player's own entity, it swings that arm back, as the vanilla client's own swing does
 * ({@code LocalPlayer.swing}), which tells the server. {@link NetworkClientSessions} gives it to every session's
 * {@code ReceivedFrames}, which let it answer each packet before the packet is delivered, so a teleport is accepted
 * before the move the player's movement answers it with.
 */
@RequiredArgsConstructor
public final class ReleaseAnswers extends SessionAdapter implements PacketAnswers<ClientSession, Packet> {
	private final @NotNull ClientListener<? super ClientSession> listener;
	/**
	 * The protocol ID of the player's own entity, which the game's start names before the server animates it.
	 */
	private volatile int entityId;

	@Override
	public void answer(@NotNull ClientSession session, @NotNull Packet packet) {
		switch (packet) {
			case ClientboundLoginPacket login -> entityId = login.getEntityId();
			case ClientboundPlayerPositionPacket position -> {
				listener.teleported(session, position.getYRot(), position.getXRot());
				session.send(new ServerboundAcceptTeleportationPacket(position.getId()));
				session.send(ServerboundPlayerLoadedPacket.INSTANCE);
			}
			case ClientboundAnimatePacket animation when animation.getEntityId() == entityId ->
					swingBack(session, animation.getAnimation());
			default -> {
			}
		}
	}

	private static void swingBack(ClientSession session, Animation animation) {
		if (animation == Animation.SWING_ARM) session.send(new ServerboundSwingPacket(Hand.MAIN_HAND));
		if (animation == Animation.SWING_OFFHAND) session.send(new ServerboundSwingPacket(Hand.OFF_HAND));
	}
}
