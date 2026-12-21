package me.whereareiam.anvil.capability.inventory.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.inventory.model.InventoryItem;
import me.whereareiam.anvil.capability.inventory.model.ItemDisplay;
import me.whereareiam.anvil.capability.inventory.model.ItemType;
import me.whereareiam.anvil.capability.inventory.type.ItemNameSource;
import me.whereareiam.anvil.edition.java.data.registry.Registry;
import me.whereareiam.anvil.edition.java.protocol.model.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Turns the protocol's stacks into the items of snapshots, keyed by the registry of the player's protocol when Anvil
 * ships one.
 */
@RequiredArgsConstructor
final class StackItems {
	private final @Nullable Registry registry;

	@Nullable InventoryItem item(int slot, @Nullable ItemStack stack) {
		if (stack == null) return null;

		return InventoryItem.builder()
				.slot(slot)
				.type(new ItemType(registry == null ? null : registry.key(stack.id()).orElse(null), stack.id()))
				.amount(stack.count())
				.display(display(stack))
				.build();
	}

	/**
	 * Names the item as the client does: by its custom name, else by its item name.
	 */
	private static ItemDisplay display(ItemStack stack) {
		ItemDisplay.ItemDisplayBuilder display = ItemDisplay.builder().lore(stack.lore());
		if (stack.customName() != null) return display.name(stack.customName()).nameSource(ItemNameSource.CUSTOM).build();
		if (stack.itemName() != null) return display.name(stack.itemName()).nameSource(ItemNameSource.ITEM).build();

		return display.build();
	}
}
