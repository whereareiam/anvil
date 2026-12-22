package me.whereareiam.anvil.capability.inventory;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.inventory.model.InventorySnapshot;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.text.model.Text;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * A container a watch found, read from the player's screen history by its number.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class ChannelScreen implements Screen {
	@NotNull
	private final ChannelInventory inventory;
	@NotNull
	private final ProtocolChannel channel;
	@NotNull
	private final ScreenHistory history;
	private final int screen;

	@Override
	public @NotNull Text title() {
		return Objects.requireNonNull(snapshot().title());
	}

	@Override
	public @NotNull Key menuType() {
		return Objects.requireNonNull(snapshot().menuType());
	}

	@Override
	public @NotNull InventorySnapshot snapshot() {
		return Objects.requireNonNull(history.screen(screen));
	}

	@Override
	public boolean open() {
		return history.latest().screen() == screen;
	}

	@Override
	public @NotNull ItemLocator items() {
		return new ChannelItemLocator(inventory, channel, this::snapshot, this::open,
				"in the screen '" + title().plain() + "'");
	}

	@Override
	public @NotNull String toString() {
		return "screen '" + title().plain() + "' (" + menuType() + ")";
	}
}
