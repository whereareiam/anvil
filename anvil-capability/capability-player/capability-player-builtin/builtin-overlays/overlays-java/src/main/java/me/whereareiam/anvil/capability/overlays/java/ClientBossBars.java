package me.whereareiam.anvil.capability.overlays.java;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.overlays.channel.OverlaysChannel;
import me.whereareiam.anvil.capability.overlays.model.BossBar;
import me.whereareiam.anvil.capability.overlays.model.BossBarEvent;
import me.whereareiam.anvil.capability.overlays.type.BossBarChange;
import me.whereareiam.anvil.capability.overlays.type.BossBarColor;
import me.whereareiam.anvil.capability.overlays.type.BossBarOverlay;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventAdd;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventRemove;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateName;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateProgress;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateProperties;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateStyle;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundBossEvent;
import me.whereareiam.anvil.edition.java.protocol.type.overlay.BossEventColor;
import me.whereareiam.anvil.edition.java.protocol.type.overlay.BossEventOverlay;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * The boss bars a player's current connection shows, in the order they were added, kept whole from the packets that
 * each change one part of a bar, and every change emitted with the whole bar. The bars belong to one connection: when
 * it ends, every bar still shown is emitted as removed. A change of a bar the server never added is ignored, as a
 * client ignores it.
 *
 * <p>The packets of a connection arrive on its packet thread and the end of a connection clears the bars from the
 * worker, so every access holds the monitor.</p>
 */
@RequiredArgsConstructor
final class ClientBossBars {
	private final @NotNull PlayerBindingContext<NoNativeSession> player;
	private final Map<UUID, BossBar> bars = new LinkedHashMap<>();

	/**
	 * Applies one boss event packet of the current connection.
	 *
	 * @param event the packet
	 */
	void apply(@NotNull ClientboundBossEvent event) {
		UUID id = event.id();
		switch (event.operation()) {
			case BossEventAdd add -> add(bar(id, add));
			case BossEventRemove ignored -> remove(id);
			case BossEventUpdateProgress update -> update(id, bar -> bar.toBuilder().progress(update.progress()).build());
			case BossEventUpdateName update -> update(id, bar -> bar.toBuilder().text(update.name()).build());
			case BossEventUpdateStyle update -> update(id, bar -> bar.toBuilder()
					.color(color(update.color()))
					.overlay(overlay(update.overlay()))
					.build());
			case BossEventUpdateProperties update -> update(id, bar -> bar.toBuilder()
					.darkensSky(update.darkenScreen())
					.playsBossMusic(update.playMusic())
					.createsFog(update.createWorldFog())
					.build());
		}
	}

	/**
	 * Removes every bar still shown and emits each as removed.
	 */
	void removeAll() {
		for (BossBar bar : clear()) emit(BossBarChange.REMOVED, bar);
	}

	/**
	 * Forgets every bar still shown without emitting anything, for a player whose overlays are no longer observed.
	 */
	void discard() {
		clear();
	}

	private synchronized List<BossBar> clear() {
		List<BossBar> removed = new ArrayList<>(bars.values());
		bars.clear();

		return removed;
	}

	private void add(BossBar bar) {
		synchronized (this) {
			bars.put(bar.id(), bar);
		}
		emit(BossBarChange.ADDED, bar);
	}

	private void remove(UUID id) {
		BossBar removed;
		synchronized (this) {
			removed = bars.remove(id);
		}
		if (removed != null) emit(BossBarChange.REMOVED, removed);
	}

	private void update(UUID id, UnaryOperator<BossBar> change) {
		BossBar updated;
		synchronized (this) {
			updated = bars.computeIfPresent(id, (ignored, bar) -> change.apply(bar));
		}
		if (updated != null) emit(BossBarChange.UPDATED, updated);
	}

	private void emit(BossBarChange change, BossBar bar) {
		player.emit(OverlaysChannel.BOSS_BAR, new BossBarEvent(change, bar));
	}

	private static BossBar bar(UUID id, BossEventAdd add) {
		return BossBar.builder()
				.id(id)
				.text(add.name())
				.progress(add.progress())
				.color(color(add.color()))
				.overlay(overlay(add.overlay()))
				.darkensSky(add.darkenScreen())
				.playsBossMusic(add.playMusic())
				.createsFog(add.createWorldFog())
				.build();
	}

	private static BossBarColor color(BossEventColor color) {
		return switch (color) {
			case PINK -> BossBarColor.PINK;
			case BLUE -> BossBarColor.BLUE;
			case RED -> BossBarColor.RED;
			case GREEN -> BossBarColor.GREEN;
			case YELLOW -> BossBarColor.YELLOW;
			case PURPLE -> BossBarColor.PURPLE;
			case WHITE -> BossBarColor.WHITE;
		};
	}

	private static BossBarOverlay overlay(BossEventOverlay overlay) {
		return switch (overlay) {
			case PROGRESS -> BossBarOverlay.PROGRESS;
			case NOTCHED_6 -> BossBarOverlay.NOTCHED_6;
			case NOTCHED_10 -> BossBarOverlay.NOTCHED_10;
			case NOTCHED_12 -> BossBarOverlay.NOTCHED_12;
			case NOTCHED_20 -> BossBarOverlay.NOTCHED_20;
		};
	}
}
