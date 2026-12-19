package me.whereareiam.anvil.capability.inventory.model;

import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventorySnapshotTest {
	private static final InventoryItem EMERALD = InventoryItem.builder()
			.slot(4)
			.type(new ItemType(Key.minecraft("emerald"), 802))
			.amount(3)
			.build();

	@Test
	void tellsThePlayersOwnInventoryFromAContainerTheServerOpened() {
		InventorySnapshot own = InventorySnapshot.builder().containerId(0).build();
		InventorySnapshot chest = InventorySnapshot.builder()
				.containerId(2)
				.screen(1)
				.menuType(Key.minecraft("generic_9x3"))
				.build();

		assertTrue(own.playerInventory());
		assertFalse(chest.playerInventory());
	}

	@Test
	void keepsTheScreenNumberAcrossLaterStatesOfOneScreen() {
		InventorySnapshot opened = InventorySnapshot.builder().containerId(2).stateId(1).screen(1).build();
		InventorySnapshot filled = opened.toBuilder().stateId(2).item(EMERALD).build();

		assertEquals(1, filled.screen());
		assertEquals(2, filled.stateId());
		assertEquals(List.of(EMERALD), filled.items());
		assertEquals(List.of(), opened.items());
	}

	@Test
	void showsAnItemWithoutDisplayAsNone() {
		assertEquals(ItemDisplay.NONE, EMERALD.display());
	}
}
