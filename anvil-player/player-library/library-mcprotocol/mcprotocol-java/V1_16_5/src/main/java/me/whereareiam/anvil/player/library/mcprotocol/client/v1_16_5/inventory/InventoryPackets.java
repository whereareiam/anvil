package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory;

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
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.session.ReleaseAnswers;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Containers of the MCProtocolLib 1.16.5 release, which has no state IDs yet: the translation reports every container
 * at state 0 and with no carried stack, which these packets do not name. A click carries an action number of its own
 * instead of the state ID, and the stack it picks up, which the client does not predict; the server then rejects the
 * click after performing it and resends the container, and {@link ReleaseAnswers} acknowledges the rejection.
 */
public final class InventoryPackets extends InventoryTranslation {
	/**
	 * The state ID the protocol reports for a release without state IDs.
	 */
	private static final int NO_STATE = 0;
	/**
	 * The action numbers a client counts, which the server echoes in its confirmation; vanilla counts them in a short.
	 */
	private static final int ACTION_NUMBERS = Short.MAX_VALUE;

	private final AtomicInteger actions = new AtomicInteger();

	public InventoryPackets(@NotNull ComponentTranslator text, @NotNull ItemTranslator items, @NotNull RegistryTranslator registries) {
		super(text, items, registries);
	}

	@Override
	protected @Nullable ClientboundPacket decodeContents(@NotNull Packet packet) {
		if (packet instanceof ServerWindowItemsPacket content)
			return new ClientboundContainerSetContent(content.getWindowId(), NO_STATE,
					items.items(content.getItems()), null);
		if (!(packet instanceof ServerSetSlotPacket slot)) return null;

		// The library reads the window ID as an unsigned byte; vanilla sends a signed one, so the cursor's -1 and the
		// inventory index container's -2 arrive as 255 and 254.
		int containerId = (byte) slot.getWindowId();
		if (containerId == INVENTORY_INDEX_CONTAINER) return new ClientboundSetPlayerInventory(slot.getSlot(), items.item(slot.getItem()));

		return new ClientboundContainerSetSlot(containerId, NO_STATE, slot.getSlot(),
				items.item(slot.getItem()));
	}

	@Override
	protected @NotNull Packet click(
			@NotNull ServerboundContainerClick click,
			@NotNull WindowAction action,
			@NotNull WindowActionParam param
	) {
		int actionNumber = actions.updateAndGet(previous -> previous % ACTION_NUMBERS + 1);
		return new ClientWindowActionPacket(click.containerId(), actionNumber, click.slot(), null, action, param);
	}
}
