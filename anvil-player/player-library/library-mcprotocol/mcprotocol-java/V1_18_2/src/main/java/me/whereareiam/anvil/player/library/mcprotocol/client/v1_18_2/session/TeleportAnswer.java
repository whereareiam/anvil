package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.session;

import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.packet.Packet;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.netty.PacketAnswers;
import org.jetbrains.annotations.NotNull;

/**
 * Reports each teleport of a client of the MCProtocolLib releases from 1.18.2 until 1.19.4 and accepts it by its ID, as the
 * vanilla client's {@code handleMovePlayer} does before it moves the player, so the acceptance reaches the server
 * before the move the player's movement answers the teleport with.
 */
@RequiredArgsConstructor
final class TeleportAnswer implements PacketAnswers<Session, Packet> {
	private final @NotNull ClientListener<? super Session> listener;

	@Override
	public void answer(@NotNull Session session, @NotNull Packet packet) {
		if (!(packet instanceof ClientboundPlayerPositionPacket position)) return;

		listener.teleported(session, position.getYaw(), position.getPitch());
		session.send(new ServerboundAcceptTeleportationPacket(position.getTeleportId()));
	}
}
