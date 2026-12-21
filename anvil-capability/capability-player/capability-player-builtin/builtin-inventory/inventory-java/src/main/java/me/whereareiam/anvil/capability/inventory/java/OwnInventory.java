package me.whereareiam.anvil.capability.inventory.java;

import lombok.Getter;
import me.whereareiam.anvil.edition.java.protocol.PlayerInventoryLayout;
import me.whereareiam.anvil.edition.java.protocol.model.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * The player's own inventory, kept by inventory index, with the state ID the server last gave it and whether the
 * server filled it. Its {@link ObservedScreen} holds it under its own monitor.
 */
final class OwnInventory {
	private final Map<Integer, ItemStack> items = new TreeMap<>();
	@Getter
	private int state;
	@Getter
	private boolean filled;

	/**
	 * Takes the whole inventory the server sent, by container slot.
	 */
	void fill(int stateId, @NotNull List<@Nullable ItemStack> stacks) {
		state = stateId;
		filled = true;
		items.clear();
		for (int slot = 0; slot < stacks.size(); slot++)
			put(PlayerInventoryLayout.inventoryIndex(slot), stacks.get(slot));
	}

	/**
	 * Takes one slot the server sent with a state ID.
	 */
	void set(int stateId, @NotNull OptionalInt index, @Nullable ItemStack stack) {
		state = stateId;
		put(index, stack);
	}

	/**
	 * Puts a stack at an inventory index, when the slot it came from has one; an empty slot removes the stack.
	 */
	void put(@NotNull OptionalInt index, @Nullable ItemStack stack) {
		if (index.isPresent()) items.compute(index.getAsInt(), (key, previous) -> stack);
	}

	@Nullable ItemStack item(int index) {
		return items.get(index);
	}

	/**
	 * Returns the inventory's stacks by the slot the inventory's own screen shows each at.
	 */
	@NotNull Map<Integer, ItemStack> bySlot() {
		Map<Integer, ItemStack> bySlot = new TreeMap<>();
		items.forEach((index, stack) -> bySlot.put(PlayerInventoryLayout.containerSlot(index).orElseThrow(), stack));

		return bySlot;
	}
}
