package me.whereareiam.anvil.capability.overlays.java;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.overlays.channel.OverlaysChannel;
import me.whereareiam.anvil.capability.overlays.model.Title;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundClearTitles;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetSubtitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitlesAnimation;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongSupplier;

/**
 * The title, subtitle and title times one connection shows, kept from its title packets as a client keeps them, and
 * each title it shows emitted. A title stays for the sum of its times from when its text arrived, measured on the
 * worker's clock as a client measures it in ticks; once that has passed, the title and the subtitle are gone. A
 * subtitle shows only together with a title, so one that arrives while no title is shown waits for the next.
 *
 * <p>Only the packet thread of its connection calls it.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class ClientTitles {
	private static final int DEFAULT_FADE_IN_TICKS = 10;
	private static final int DEFAULT_STAY_TICKS = 70;
	private static final int DEFAULT_FADE_OUT_TICKS = 20;
	private static final long TICK_NANOS = 50_000_000L;

	@NotNull
	private final PlayerBindingContext<NoNativeSession> player;
	@NotNull
	private final LongSupplier nanoClock;
	private @Nullable String title;
	private @Nullable String subtitle;
	private long shownUntil;
	private int fadeInTicks = DEFAULT_FADE_IN_TICKS;
	private int stayTicks = DEFAULT_STAY_TICKS;
	private int fadeOutTicks = DEFAULT_FADE_OUT_TICKS;

	void title(@NotNull ClientboundSetTitleText packet) {
		expire();
		title = packet.text();
		shownUntil = nanoClock.getAsLong() + displayNanos();
		player.emit(OverlaysChannel.TITLE, shown(title));
	}

	void subtitle(@NotNull ClientboundSetSubtitleText packet) {
		expire();
		subtitle = packet.text();
		if (title != null) player.emit(OverlaysChannel.TITLE, shown(title));
	}

	/**
	 * Sets the times a negative value leaves unchanged and restarts a title still shown with them.
	 */
	void times(@NotNull ClientboundSetTitlesAnimation packet) {
		expire();
		if (packet.fadeIn() >= 0) fadeInTicks = packet.fadeIn();
		if (packet.stay() >= 0) stayTicks = packet.stay();
		if (packet.fadeOut() >= 0) fadeOutTicks = packet.fadeOut();
		if (title != null) shownUntil = nanoClock.getAsLong() + displayNanos();
	}

	void cleared(@NotNull ClientboundClearTitles packet) {
		title = null;
		subtitle = null;
		if (!packet.resetTimes()) return;

		fadeInTicks = DEFAULT_FADE_IN_TICKS;
		stayTicks = DEFAULT_STAY_TICKS;
		fadeOutTicks = DEFAULT_FADE_OUT_TICKS;
	}

	private void expire() {
		if (title == null || nanoClock.getAsLong() - shownUntil < 0) return;

		title = null;
		subtitle = null;
	}

	private long displayNanos() {
		return (long) (fadeInTicks + stayTicks + fadeOutTicks) * TICK_NANOS;
	}

	private Title shown(String text) {
		return Title.builder()
				.title(text)
				.subtitle(subtitle == null ? "" : subtitle)
				.fadeInTicks(fadeInTicks)
				.stayTicks(stayTicks)
				.fadeOutTicks(fadeOutTicks)
				.build();
	}
}
