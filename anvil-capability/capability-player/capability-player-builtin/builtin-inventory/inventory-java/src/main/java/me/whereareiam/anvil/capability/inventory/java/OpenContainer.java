package me.whereareiam.anvil.capability.inventory.java;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.PlayerInventoryLayout;
import me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.text.Text;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * The container the server opened, or the player's own inventory while it opened none: its ID, the state ID the
 * server last gave it, its slots and whether the server filled it. An opened container shows the main part and the
 * hotbar of the player's {@link OwnInventory} at its last slots, so a stack put into one of those also goes into the
 * inventory. Its {@link ObservedScreen} holds it under its own monitor.
 */
@RequiredArgsConstructor
final class OpenContainer {
	private final @NotNull OwnInventory inventory;
	private final Map<Integer, ItemStack> items = new TreeMap<>();
	@Getter
	private int id = PlayerInventoryLayout.CONTAINER_ID;
	@Getter
	private int state;
	private int slots;
	@Getter
	private boolean filled;
	@Getter
	private @Nullable Key menuType;
	@Getter
	private @Nullable Text title;

	/**
	 * Tells whether the player's own inventory is the screen, because the server opened no container.
	 */
	boolean isOwnInventory() {
		return id == PlayerInventoryLayout.CONTAINER_ID;
	}

	void open(int containerId, @NotNull Key menuType, @NotNull Text title) {
		this.id = containerId;
		this.state = 0;
		this.slots = 0;
		this.filled = false;

		this.menuType = menuType;
		this.title = title;
		items.clear();
	}

	void close() {
		id = PlayerInventoryLayout.CONTAINER_ID;
		menuType = null;
		title = null;
		items.clear();
	}

	/**
	 * Takes the whole container the server sent, by container slot.
	 */
	void fill(int stateId, @NotNull List<@Nullable ItemStack> stacks) {
		state = stateId;
		slots = stacks.size();
		filled = true;
		items.clear();
		for (int slot = 0; slot < stacks.size(); slot++)
			put(slot, stacks.get(slot));
	}

	/**
	 * Takes one slot the server sent with a state ID.
	 */
	void set(int stateId, int slot, @Nullable ItemStack stack) {
		state = stateId;
		put(slot, stack);
	}

	/**
	 * Shows an inventory slot in the container, when the container shows it.
	 *
	 * @return whether the container shows the slot
	 */
	boolean show(int index) {
		OptionalInt slot = PlayerInventoryLayout.menuSlot(index, slots);
		if (slot.isEmpty()) return false;

		items.compute(slot.getAsInt(), (key, previous) -> inventory.item(index));

		return true;
	}

	@NotNull Map<Integer, ItemStack> items() {
		return Collections.unmodifiableMap(items);
	}

	/**
	 * Puts a stack, mirroring a slot that shows the inventory into it; an empty slot removes the stack.
	 */
	private void put(int slot, @Nullable ItemStack stack) {
		items.compute(slot, (key, previous) -> stack);
		inventory.put(PlayerInventoryLayout.menuInventoryIndex(slot, slots), stack);
	}
}
