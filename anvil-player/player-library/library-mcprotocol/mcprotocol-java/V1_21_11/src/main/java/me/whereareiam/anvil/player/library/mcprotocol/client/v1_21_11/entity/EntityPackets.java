package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.entity;

import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import org.cloudburstmc.math.vector.Vector3d;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityPositionSyncPacket;
import org.jetbrains.annotations.NotNull;

/**
 * Entities of the MCProtocolLib 1.21.11 release, whose position sync carries the entity's position.
 */
public final class EntityPackets extends SyncedEntityTranslation {
	/**
	 * Creates the entity translation of one session.
	 *
	 * @param text translates the release's text components
	 * @param items translates the release's item stacks
	 */
	public EntityPackets(
			@NotNull ComponentTranslator text,
			@NotNull ItemTranslator items,
			@NotNull RegistryTranslator registries
	) {
		super(text, items, registries);
	}

	@Override
	protected @NotNull Vector3d syncedPosition(@NotNull ClientboundEntityPositionSyncPacket sync) {
		return sync.getPosition();
	}
}
