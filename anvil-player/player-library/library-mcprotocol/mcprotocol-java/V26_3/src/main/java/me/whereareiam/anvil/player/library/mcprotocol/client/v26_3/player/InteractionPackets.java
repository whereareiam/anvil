package me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.player;

import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundPunch;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.player.InteractionTranslation;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPunchPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Interaction of the MCProtocolLib 26.3 release, whose server plays the arm swing of every use itself, so the release
 * carries no swing; its client follows each attack with a punch.
 */
public final class InteractionPackets extends InteractionTranslation {
	@Override
	protected @NotNull Set<Class<? extends JavaPacket>> releasePackets() {
		return Set.of(ServerboundPunch.class);
	}

	@Override
	protected @Nullable Packet encodeRelease(@NotNull ServerboundPacket packet) {
		return packet instanceof ServerboundPunch ? ServerboundPunchPacket.INSTANCE : null;
	}
}
