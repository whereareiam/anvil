package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory;

import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetHeldSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetCarriedItemPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Containers and the held item of the MCProtocolLib 1.20.6 and 1.21.1 releases. The server addresses the player's own
 * inventory through the slot packet of a container of its own, which the translation reports as {@link
 * ClientboundSetPlayerInventory}, and clicks carry the clicked stack as a full item stack.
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

	/**
	 * The container whose slot packet addresses a slot of the player's inventory by its inventory index.
	 */
	private static final int INVENTORY_INDEX_CONTAINER = -2;

	/**
	 * Reads a slot packet. The library reads its container ID as an unsigned byte; vanilla sends a signed one, so the
	 * cursor's {@code -1} and the inventory index container's {@code -2} arrive as 255 and 254.
	 */
	@Override
	protected @Nullable ClientboundPacket decodeSlot(@NotNull Packet packet) {
		if (!(packet instanceof ClientboundContainerSetSlotPacket slot)) return null;

		int containerId = (byte) slot.getContainerId();
		if (containerId == INVENTORY_INDEX_CONTAINER) return new ClientboundSetPlayerInventory(slot.getSlot(), items.item(slot.getItem()));

		return new ClientboundContainerSetSlot(containerId, slot.getStateId(), slot.getSlot(),
				items.item(slot.getItem()));
	}

	@Override
	protected @Nullable ClientboundPacket decodeHeldSlot(@NotNull Packet packet) {
		if (!(packet instanceof ClientboundSetCarriedItemPacket held)) return null;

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
