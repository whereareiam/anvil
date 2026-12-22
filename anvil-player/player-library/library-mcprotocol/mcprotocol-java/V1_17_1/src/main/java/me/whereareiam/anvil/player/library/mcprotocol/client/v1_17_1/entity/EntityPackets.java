package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.entity;

import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerRemoveEntitiesPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity.EntityTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.ItemTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Entities of the MCProtocolLib 1.17.1 release, which removes entities through the packet Minecraft 1.17 named after
 * the removal.
 */
public final class EntityPackets extends EntityTranslation {
	public EntityPackets(@NotNull ComponentTranslator text, @NotNull ItemTranslator items, @NotNull RegistryTranslator registries) {
		super(EntityDataTable.LAYOUT, text, items, registries);
	}

	@Override
	protected @Nullable ClientboundPacket decodeRemoval(@NotNull Packet packet) {
		if (!(packet instanceof ServerRemoveEntitiesPacket removed)) return null;

		return removed(removed.getEntityIds());
	}
}
