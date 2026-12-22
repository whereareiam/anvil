package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory;

import me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack;
import me.whereareiam.anvil.player.api.text.model.Text;
import me.whereareiam.anvil.player.api.text.model.TextColor;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.TextTranslator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ComponentItemTranslatorTest {
	private final ComponentItemTranslator items = new ComponentItemTranslator(new TextTranslator());

	@Test
	void readsTheCustomNameItemNameAndLoreComponents() {
		DataComponents components = new DataComponents(new HashMap<>());
		components.put(DataComponentTypes.CUSTOM_NAME, Component.text("Buy", NamedTextColor.GREEN));
		components.put(DataComponentTypes.ITEM_NAME, Component.text("Emerald Token"));
		components.put(DataComponentTypes.LORE, List.of(Component.text("Costs 64 coins"), Component.text("Click to buy")));

		ItemStack item = items.item(new org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack(791, 3, components));

		assertEquals("Buy", item.customName().plain());
		assertEquals(TextColor.GREEN, item.customName().style().color());
		assertEquals("Emerald Token", item.itemName().plain());
		assertEquals(List.of("Costs 64 coins", "Click to buy"), item.lore().stream().map(Text::plain).toList());
		assertEquals(791, item.id());
		assertEquals(3, item.count());
	}

	@Test
	void readsAStackWithoutComponentsAsUnnamed() {
		assertEquals(ItemStack.of(791, 3), items.item(new org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack(791, 3)));
		assertEquals(ItemStack.of(791, 3), items.item(new org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack(791, 3,
				new DataComponents(new HashMap<>()))));
	}

	@Test
	void readsNoStackForAnEmptySlot() {
		assertNull(items.item(null));
		assertNull(items.item(new org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack(791, 0)));
	}
}
