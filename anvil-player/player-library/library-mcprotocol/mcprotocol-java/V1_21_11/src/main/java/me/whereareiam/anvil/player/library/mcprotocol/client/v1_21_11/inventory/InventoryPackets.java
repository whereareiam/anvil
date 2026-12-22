package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory;

import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetHeldSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ValueTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.InventoryTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHeldSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Containers and the held item of the MCProtocolLib 1.21.11 release, whose server addresses the player's own
 * inventory with a packet of its own and whose clicks describe items as hashed stacks.
 */
public final class InventoryPackets extends InventoryTranslation {
	/**
	 * Creates the inventory translation of the release.
	 *
	 * @param text translates the release's text components
	 * @param items translates the release's item stacks
	 */
	public InventoryPackets(
			@NotNull ComponentTranslator text,
			@NotNull ItemTranslator items,
			@NotNull RegistryTranslator registries
	) {
		super(text, items, registries);
	}

	@Override
	protected @Nullable ClientboundPacket decodeSlot(@NotNull Packet packet) {
		if (packet instanceof ClientboundContainerSetSlotPacket slot)
			return new ClientboundContainerSetSlot(slot.getContainerId(), slot.getStateId(), slot.getSlot(),
					items.item(slot.getItem()));
		if (packet instanceof ClientboundSetPlayerInventoryPacket inventory)
			return new ClientboundSetPlayerInventory(inventory.getSlot(),
					items.item(inventory.getContents()));

		return null;
	}

	@Override
	protected @Nullable ClientboundPacket decodeHeldSlot(@NotNull Packet packet) {
		if (!(packet instanceof ClientboundSetHeldSlotPacket held)) return null;

		return new ClientboundSetHeldSlot(held.getSlot());
	}

	@Override
	protected @NotNull Packet click(
			@NotNull ServerboundContainerClick click,
			@NotNull ContainerActionType type,
			@NotNull ContainerAction action
	) {
		return new ServerboundContainerClickPacket(click.containerId(), click.stateId(), click.slot(), type,
				action, null, Map.of());
	}
}
