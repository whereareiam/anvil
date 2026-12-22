package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.netty.PacketAnswers;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.jetbrains.annotations.NotNull;

/**
 * Reports each teleport of a client of the MCProtocolLib releases from 1.20.5 until 1.21.1 and accepts it by its ID, as the
 * vanilla client's {@code handleMovePlayer} does before it moves the player, so the acceptance reaches the server
 * before the move the player's movement answers the teleport with.
 */
@RequiredArgsConstructor
public final class TeleportAnswer implements PacketAnswers<Session, Packet> {
	private final @NotNull ClientListener<? super Session> listener;

	@Override
	public void answer(@NotNull Session session, @NotNull Packet packet) {
		if (!(packet instanceof ClientboundPlayerPositionPacket position)) return;

		listener.teleported(session, position.getYaw(), position.getPitch());
		session.send(new ServerboundAcceptTeleportationPacket(position.getTeleportId()));
	}
}
