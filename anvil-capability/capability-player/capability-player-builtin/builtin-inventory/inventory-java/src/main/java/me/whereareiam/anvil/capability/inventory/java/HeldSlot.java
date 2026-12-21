package me.whereareiam.anvil.capability.inventory.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.PlayerInventoryLayout;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.player.ServerboundSetCarriedItem;
import org.jetbrains.annotations.NotNull;

/**
 * The hotbar slot a player selected and the one it last told the server. Packet listeners and operations run on
 * different threads, so every access holds the monitor.
 */
@RequiredArgsConstructor
final class HeldSlot {
	private final @NotNull JavaProtocol protocol;
	private int selected;
	private int told;

	synchronized void select(int slot) {
		selected = slot;
		tell();
	}

	synchronized void selectedByServer(int slot) {
		if (PlayerInventoryLayout.hotbar(slot)) select(slot);
	}

	synchronized void joined() {
		selected = PlayerInventoryLayout.HOTBAR;
		told = PlayerInventoryLayout.HOTBAR;
	}

	synchronized void respawned() {
		selected = PlayerInventoryLayout.HOTBAR;
	}

	private void tell() {
		if (selected == told) return;

		protocol.send(new ServerboundSetCarriedItem(selected));
		told = selected;
	}
}
