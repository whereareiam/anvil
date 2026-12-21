package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6;

import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundCustomPayloadPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundCustomPayloadPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Custom payloads of the MCProtocolLib releases from 1.20.6 on, which keep both directions in the common package, so
 * one packet of each serves the configuration and the game phase.
 */
public final class PayloadPackets implements PacketTranslation<Packet> {
	@Override
	public @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundCustomPayload.class, ServerboundCustomPayload.class);
	}

	@Override
	public @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		if (!(packet instanceof ClientboundCustomPayloadPacket payload)) return null;

		return new ClientboundCustomPayload(me.whereareiam.anvil.player.api.model.Key.parse(payload.getChannel().asString()),
				payload.getData());
	}

	@Override
	public @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		if (!(packet instanceof ServerboundCustomPayload payload)) return null;

		return new ServerboundCustomPayloadPacket(Key.key(payload.channel().toString()), payload.payload());
	}
}
