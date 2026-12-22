package me.whereareiam.anvil.capability.inventory.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.inventory.model.InventorySnapshot;
import me.whereareiam.anvil.edition.java.protocol.PlayerInventoryLayout;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.type.ClickType;
import me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.text.Text;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The screen a player sees, the player's own inventory beside it and the IDs its clicks carry. Packet listeners and
 * operations run on different threads, so every access holds the monitor; each change returns the snapshot to
 * publish, or {@code null} when the packet did not change a filled screen.
 *
 * <p>The inventory is kept by inventory index in {@link OwnInventory}. While the player's inventory is the screen,
 * its items are the inventory's at their container slots; while another container is, the {@link OpenContainer}
 * keeps its own slots and shows the inventory's main part and hotbar at its last ones.</p>
 */
@RequiredArgsConstructor
final class ObservedScreen {
	private final @NotNull StackItems stacks;
	private final OwnInventory inventory = new OwnInventory();
	private final OpenContainer container = new OpenContainer(inventory);
	private int screen;

	synchronized void open(int containerId, @NotNull Key menuType, @NotNull Text title) {
		screen++;
		container.open(containerId, menuType, title);
	}

	synchronized @Nullable InventorySnapshot close() {
		if (container.isOwnInventory()) return null;

		screen++;
		container.close();

		return snapshot();
	}

	synchronized @Nullable InventorySnapshot fill(int containerId, int stateId, List<@Nullable ItemStack> stacks) {
		if (containerId == PlayerInventoryLayout.CONTAINER_ID) {
			inventory.fill(stateId, stacks);
			if (container.isOwnInventory()) return published(PlayerInventoryLayout.CONTAINER_ID);

			for (int index = PlayerInventoryLayout.HOTBAR; index < PlayerInventoryLayout.ARMOR; index++)
				container.show(index);
			return published(container.id());
		}
		if (containerId != container.id()) return null;

		container.fill(stateId, stacks);

		return snapshot();
	}

	synchronized @Nullable InventorySnapshot set(int containerId, int stateId, int slot, @Nullable ItemStack stack) {
		if (slot < 0) return null;
		if (containerId == PlayerInventoryLayout.CONTAINER_ID) {
			OptionalInt index = PlayerInventoryLayout.inventoryIndex(slot);
			inventory.set(stateId, index, stack);
			if (container.isOwnInventory()) return published(PlayerInventoryLayout.CONTAINER_ID);

			return index.isPresent() && container.show(index.getAsInt()) ? published(container.id()) : null;
		}
		if (containerId != container.id()) return null;

		container.set(stateId, slot, stack);

		return published(containerId);
	}

	synchronized @Nullable InventorySnapshot setInventory(int index, @Nullable ItemStack stack) {
		if (PlayerInventoryLayout.containerSlot(index).isEmpty()) return null;

		inventory.put(OptionalInt.of(index), stack);
		if (container.isOwnInventory()) return published(PlayerInventoryLayout.CONTAINER_ID);

		return container.show(index) ? published(container.id()) : null;
	}

	synchronized @NotNull ServerboundContainerClick click(int slot, ClickType clickType, int button) {
		return ServerboundContainerClick.builder()
				.containerId(container.id())
				.stateId(container.isOwnInventory() ? inventory.state() : container.state())
				.slot(slot)
				.button(button)
				.clickType(clickType)
				.build();
	}

	/**
	 * Returns the snapshot of the screen when the changed container is the screen and the server filled it.
	 */
	private @Nullable InventorySnapshot published(int changed) {
		if (changed != container.id()) return null;

		return (container.isOwnInventory() ? inventory.filled() : container.filled()) ? snapshot() : null;
	}

	private InventorySnapshot snapshot() {
		boolean ownInventory = container.isOwnInventory();
		InventorySnapshot.InventorySnapshotBuilder snapshot = InventorySnapshot.builder()
				.containerId(container.id())
				.stateId(ownInventory ? inventory.state() : container.state())
				.screen(screen)
				.menuType(container.menuType())
				.title(container.title());
		Map<Integer, ItemStack> items = ownInventory ? inventory.bySlot() : container.items();
		items.forEach((slot, stack) -> snapshot.item(stacks.item(slot, stack)));

		return snapshot.build();
	}
}
