package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.inventory;

import com.github.steveice10.mc.protocol.data.game.window.WindowAction;
import com.github.steveice10.mc.protocol.data.game.window.WindowActionParam;
import com.github.steveice10.mc.protocol.packet.ingame.client.window.ClientWindowActionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.window.ServerSetSlotPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.window.ServerWindowItemsPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetContent;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.ValueTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.InventoryTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.ItemTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Containers of the MCProtocolLib 1.17.1 release, which carry the state IDs Minecraft 1.17 introduced, and a click
 * carries the container's state ID and no predicted slots, so the server confirms nothing.
 */
public final class InventoryPackets extends InventoryTranslation {
	public InventoryPackets(@NotNull ComponentTranslator text, @NotNull ItemTranslator items, @NotNull RegistryTranslator registries) {
		super(text, items, registries);
	}

	@Override
	protected @Nullable ClientboundPacket decodeContents(@NotNull Packet packet) {
		if (packet instanceof ServerWindowItemsPacket content)
			return new ClientboundContainerSetContent(content.getWindowId(), content.getStateId(),
					items.items(content.getItems()), items.item(content.getCarriedItem()));
		if (!(packet instanceof ServerSetSlotPacket slot)) return null;

		// The library reads the window ID as an unsigned byte; vanilla sends a signed one, so the cursor's -1 and the
		// inventory index container's -2 arrive as 255 and 254.
		int containerId = (byte) slot.getWindowId();
		if (containerId == INVENTORY_INDEX_CONTAINER) return new ClientboundSetPlayerInventory(slot.getSlot(), items.item(slot.getItem()));

		return new ClientboundContainerSetSlot(containerId, slot.getStateId(), slot.getSlot(),
				items.item(slot.getItem()));
	}

	@Override
	protected @NotNull Packet click(
			@NotNull ServerboundContainerClick click,
			@NotNull WindowAction action,
			@NotNull WindowActionParam param
	) {
		return new ClientWindowActionPacket(click.containerId(), click.stateId(), click.slot(), action, param,
				null, Map.of());
	}
}
