package me.whereareiam.anvil.capability.inventory.java;

import me.whereareiam.anvil.capability.inventory.channel.InventoryChannel;
import me.whereareiam.anvil.capability.inventory.model.InventoryAction;
import me.whereareiam.anvil.capability.inventory.model.InventorySnapshot;
import me.whereareiam.anvil.capability.inventory.type.InventoryClick;
import me.whereareiam.anvil.edition.java.data.registry.JavaRegistryData;
import me.whereareiam.anvil.edition.java.data.registry.Registry;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.PlayerInventoryLayout;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ClientboundContainerClose;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ClientboundContainerSetContent;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ClientboundOpenScreen;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.player.ClientboundSetHeldSlot;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.type.interaction.ClickType;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Installs the built-in inventory capability for players that speak the Java Edition protocol: it registers hotbar
 * selection and container clicks, keeps the screen the player's packets describe and emits every change of it as an
 * {@link InventorySnapshot}. The observed screen and its state ID belong to the player and survive reconnects.
 *
 * <p>The player holds a hotbar slot as the vanilla client does: a test's selection and the server's selection of a
 * hotbar slot select it, and the player tells the server the selected slot whenever it differs from the one the server
 * was last told ({@code MultiPlayerGameMode.ensureHasSentCarriedItem}). A login starts with the first slot selected
 * and told; a respawn selects the first slot of the new player's inventory again, and the server's selection that
 * follows every respawn decides what the player tells. The vanilla client tells the slot with its next tick, the
 * player at once.</p>
 *
 * <p>The player keeps its screens as the vanilla client does ({@code ClientPacketListener}). A container the server
 * opens is the screen until the server closes it, whatever the ID of the closing packet, or opens another; the
 * contents of other containers and the cursor's slot are ignored. The player's own inventory is kept beside it: an
 * opened container shows the main inventory and the hotbar as its last slots, so a change of either shows in both. A
 * new screen is published once the server filled it, and each item carries its type's registry key from the registry
 * data of the player's protocol, with its names and lore.</p>
 */
public final class JavaInventoryExtension implements WorkerExtension {

	@Override
	public @NotNull String id() {
		return InventoryChannel.ID;
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		Registry items = JavaRegistryData.shipped().find(protocol.protocolNumber())
				.flatMap(registries -> registries.find(VanillaRegistry.ITEM))
				.orElse(null);
		ObservedScreen screen = new ObservedScreen(new StackItems(items));
		HeldSlot held = new HeldSlot(protocol);
		operations.register(InventoryChannel.SELECT, selection -> {
			held.select(selection.slot());
			return null;
		});
		operations.register(InventoryChannel.CLICK, action -> {
			protocol.send(click(screen, action));
			return null;
		});

		Subscription listening = Subscription.all(
				protocol.listen(ClientboundLogin.class, ignored -> held.joined()),
				protocol.listen(ClientboundRespawn.class, ignored -> held.respawned()),
				protocol.listen(ClientboundSetHeldSlot.class, selection -> held.selectedByServer(selection.slot())),
				protocol.listen(ClientboundOpenScreen.class, open ->
						screen.open(open.containerId(), open.menuType(), open.title())),
				protocol.listen(ClientboundContainerClose.class, ignored -> publish(player, screen.close())),
				protocol.listen(ClientboundContainerSetContent.class, content -> publish(player,
						screen.fill(content.containerId(), content.stateId(), content.items()))),
				protocol.listen(ClientboundContainerSetSlot.class, slot -> publish(player,
						screen.set(slot.containerId(), slot.stateId(), slot.slot(), slot.item()))),
				protocol.listen(ClientboundSetPlayerInventory.class, slot ->
						publish(player, screen.setInventory(slot.slot(), slot.item())))
		);

		return listening::close;
	}

	private static ServerboundContainerClick click(ObservedScreen screen, InventoryAction action) {
		if (action.click() == InventoryClick.HOTBAR_SWAP && !swapButton(action.button()))
			throw new IllegalArgumentException("Invalid hotbar button: " + action.button());

		int slot = action.slot();

		return switch (action.click()) {
			case LEFT -> screen.click(slot, ClickType.PICKUP, ClickType.PRIMARY_BUTTON);
			case RIGHT -> screen.click(slot, ClickType.PICKUP, ClickType.SECONDARY_BUTTON);
			case SHIFT_LEFT -> screen.click(slot, ClickType.QUICK_MOVE, ClickType.PRIMARY_BUTTON);
			case HOTBAR_SWAP -> screen.click(slot, ClickType.SWAP, action.button());
			case DROP_ONE -> screen.click(slot, ClickType.THROW, ClickType.PRIMARY_BUTTON);
			case DROP_STACK -> screen.click(slot, ClickType.THROW, ClickType.SECONDARY_BUTTON);
		};
	}

	/**
	 * Tells whether a hotbar swap's button names a slot to swap with: a hotbar slot or the off hand, by inventory
	 * index.
	 */
	private static boolean swapButton(int button) {
		return PlayerInventoryLayout.hotbar(button) || button == PlayerInventoryLayout.OFF_HAND;
	}

	private static void publish(PlayerBindingContext player, @Nullable InventorySnapshot snapshot) {
		if (snapshot != null) player.emit(InventoryChannel.CHANGED, snapshot);
	}
}
