package me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.entity;

import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.entity.SyncedEntityTranslation;
import org.cloudburstmc.math.vector.Vector3d;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityPositionSyncPacket;
import org.jetbrains.annotations.NotNull;

/**
 * Entities of the MCProtocolLib 26.3 release, whose position sync either places an entity at once or moves it in
 * steps, which the client interpolates; the protocol places the entity where the last step ends.
 */
public final class EntityPackets extends SyncedEntityTranslation {
	public EntityPackets(
			@NotNull ComponentTranslator text,
			@NotNull ItemTranslator items,
			@NotNull RegistryTranslator registries
	) {
		super(text, items, registries);
	}

	@Override
	protected @NotNull Vector3d syncedPosition(@NotNull ClientboundEntityPositionSyncPacket sync) {
		if (!sync.isStepped()) return sync.getEndPosition();

		return sync.getSteps().getLast().position();
	}
}
