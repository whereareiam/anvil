package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory;

import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerClose;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetContent;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundOpenScreen;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.type.ClickType;
import me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetHeldSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ServerboundSetCarriedItem;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.text.Text;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.TextTranslator;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerActionType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.CreativeGrabAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.DropItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.FillStackAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.MoveToHotbarAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ShiftClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.SpreadItemAction;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundSetHeldSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerClosePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetPlayerInventoryPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSetCarriedItemPacket;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryPacketsTest {
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftCodec.CODEC.getProtocolVersion());

	private final InventoryPackets packets =
			new InventoryPackets(new TextTranslator(), new ComponentItemTranslator(new TextTranslator()), REGISTRIES);

	@Test
	void readsTheContainerTheServerCloses() {
		assertEquals(new ClientboundContainerClose(2), packets.decode(new ClientboundContainerClosePacket(2)));
	}

	@Test
	void decodesAnOpenedContainerWithItsMenuTypeAndPlainTitle() {
		ClientboundOpenScreenPacket chest = new ClientboundOpenScreenPacket(2, ContainerType.GENERIC_9X1,
				Component.text("Chest"));
		ClientboundOpenScreenPacket map = new ClientboundOpenScreenPacket(3, ContainerType.CARTOGRAPHY,
				Component.text("Map"));

		assertEquals(new ClientboundOpenScreen(2, Key.minecraft("generic_9x1"), Text.literal("Chest")), packets.decode(chest));
		assertEquals(Key.minecraft("cartography_table"),
				assertInstanceOf(ClientboundOpenScreen.class, packets.decode(map)).menuType());
	}

	@Test
	void decodesContainerContentsWithAnEmptySlotForEachMissingStack() {
		ClientboundContainerSetContentPacket content = new ClientboundContainerSetContentPacket(2, 7,
				stacks(null, stack(800, 3)), stack(5, 1));

		assertEquals(new ClientboundContainerSetContent(2, 7, Arrays.asList(null, ItemStack.of(800, 3)),
				ItemStack.of(5, 1)), packets.decode(content));
	}

	@Test
	void decodesSlotsOfAContainerAndOfTheCursor() {
		assertEquals(new ClientboundContainerSetSlot(2, 8, 0, ItemStack.of(1, 64)),
				packets.decode(new ClientboundContainerSetSlotPacket(2, 8, 0, stack(1, 64))));
		assertEquals(new ClientboundContainerSetSlot(-1, 8, -1, null),
				packets.decode(new ClientboundContainerSetSlotPacket(-1, 8, -1, null)));
	}

	@Test
	void decodesASlotOfThePlayersInventory() {
		assertEquals(new ClientboundSetPlayerInventory(40, ItemStack.of(5, 1)),
				packets.decode(new ClientboundSetPlayerInventoryPacket(40, stack(5, 1))));
		assertEquals(new ClientboundSetPlayerInventory(3, null),
				packets.decode(new ClientboundSetPlayerInventoryPacket(3, null)));
	}

	@Test
	void encodesTheHeldHotbarSlot() {
		ServerboundSetCarriedItemPacket packet = assertInstanceOf(ServerboundSetCarriedItemPacket.class,
				packets.encode(new ServerboundSetCarriedItem(3)));

		assertEquals(3, packet.getSlot());
	}

	@Test
	void encodesAClickWithTheContainerStateAndWithoutPredictedItems() {
		ServerboundContainerClickPacket packet = assertInstanceOf(ServerboundContainerClickPacket.class,
				packets.encode(click(ClickType.PICKUP, 0)));

		assertEquals(2, packet.getContainerId());
		assertEquals(7, packet.getStateId());
		assertEquals(4, packet.getSlot());
		assertEquals(ContainerActionType.CLICK_ITEM, packet.getAction());
		assertEquals(ClickItemAction.LEFT_CLICK, packet.getParam());
		assertNull(packet.getCarriedItem());
		assertTrue(packet.getChangedSlots().isEmpty());
	}

	@Test
	void encodesEachClickTypeAndButtonAsItsContainerAction() {
		assertAction(ClickType.PICKUP, 0, ContainerActionType.CLICK_ITEM, ClickItemAction.LEFT_CLICK);
		assertAction(ClickType.PICKUP, 1, ContainerActionType.CLICK_ITEM, ClickItemAction.RIGHT_CLICK);
		assertAction(ClickType.QUICK_MOVE, 0, ContainerActionType.SHIFT_CLICK_ITEM, ShiftClickItemAction.LEFT_CLICK);
		assertAction(ClickType.QUICK_MOVE, 1, ContainerActionType.SHIFT_CLICK_ITEM, ShiftClickItemAction.RIGHT_CLICK);
		assertAction(ClickType.SWAP, 0, ContainerActionType.MOVE_TO_HOTBAR_SLOT, MoveToHotbarAction.SLOT_1);
		assertAction(ClickType.SWAP, 8, ContainerActionType.MOVE_TO_HOTBAR_SLOT, MoveToHotbarAction.SLOT_9);
		assertAction(ClickType.SWAP, 40, ContainerActionType.MOVE_TO_HOTBAR_SLOT, MoveToHotbarAction.OFF_HAND);
		assertAction(ClickType.CLONE, 2, ContainerActionType.CREATIVE_GRAB_MAX_STACK, CreativeGrabAction.GRAB);
		assertAction(ClickType.THROW, 0, ContainerActionType.DROP_ITEM, DropItemAction.DROP_FROM_SELECTED);
		assertAction(ClickType.THROW, 1, ContainerActionType.DROP_ITEM, DropItemAction.DROP_SELECTED_STACK);
		assertAction(ClickType.QUICK_CRAFT, 0, ContainerActionType.SPREAD_ITEM, SpreadItemAction.LEFT_MOUSE_BEGIN_DRAG);
		assertAction(ClickType.QUICK_CRAFT, 5, ContainerActionType.SPREAD_ITEM, SpreadItemAction.RIGHT_MOUSE_ADD_SLOT);
		assertAction(ClickType.QUICK_CRAFT, 10, ContainerActionType.SPREAD_ITEM,
				SpreadItemAction.MIDDLE_MOUSE_END_DRAG);
		assertAction(ClickType.PICKUP_ALL, 0, ContainerActionType.FILL_STACK, FillStackAction.FILL);
	}

	@Test
	void refusesAButtonTheClickTypeDoesNotHave() {
		assertThrows(IllegalArgumentException.class, () -> packets.encode(click(ClickType.PICKUP, 2)));
		assertThrows(IllegalArgumentException.class, () -> packets.encode(click(ClickType.SWAP, 9)));
		assertThrows(IllegalArgumentException.class, () -> packets.encode(click(ClickType.THROW, 2)));
		assertThrows(IllegalArgumentException.class, () -> packets.encode(click(ClickType.QUICK_CRAFT, 3)));
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void readsTheHeldSlotTheServerSelects() {
		assertEquals(new ClientboundSetHeldSlot(6), packets.decode(new ClientboundSetHeldSlotPacket(6)));
	}

	@Test
	void carriesEveryInventoryPacketOfTheRelease() {
		assertEquals(Set.of(
				ClientboundOpenScreen.class,
				ClientboundContainerClose.class,
				ClientboundContainerSetContent.class,
				ClientboundContainerSetSlot.class,
				ClientboundSetPlayerInventory.class,
				ClientboundSetHeldSlot.class,
				ServerboundSetCarriedItem.class,
				ServerboundContainerClick.class
		), packets.packets());
	}

	private void assertAction(ClickType type, int button, ContainerActionType action, ContainerAction param) {
		ServerboundContainerClickPacket packet = (ServerboundContainerClickPacket) packets.encode(click(type, button));

		assertEquals(action, packet.getAction(), type + " " + button);
		assertEquals(param, packet.getParam(), type + " " + button);
	}

	private static ServerboundContainerClick click(ClickType type, int button) {
		return ServerboundContainerClick.builder()
				.containerId(2)
				.stateId(7)
				.slot(4)
				.clickType(type)
				.button(button)
				.build();
	}

	private static org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack stack(int id, int count) {
		return new org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack(id, count);
	}

	private static org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack[] stacks(
			org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack... stacks
	) {
		return stacks;
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
