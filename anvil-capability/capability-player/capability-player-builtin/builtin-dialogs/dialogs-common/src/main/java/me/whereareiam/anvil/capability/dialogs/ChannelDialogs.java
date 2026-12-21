package me.whereareiam.anvil.capability.dialogs;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.model.player.Expectation;
import me.whereareiam.anvil.capability.api.history.HistoryCursor;
import me.whereareiam.anvil.capability.commands.Commands;
import me.whereareiam.anvil.capability.dialogs.channel.DialogsChannel;
import me.whereareiam.anvil.capability.dialogs.model.click.CommandConfirmation;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.ConfirmScreen;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.WaitingScreen;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Dialogs capability driven over a player's typed channel: the events the worker reports move the player's
 * {@link ClientScreens} as they move the client's, and {@link ShownDialogs} keeps every dialog shown, across
 * reconnects, resolving registry references through the last dialog registry the server sent. What the test does on
 * the screens goes to {@link ScreenInput}, which checks commands through the player's {@link Commands}, if it has them,
 * and sends clicks to the worker's dialogs extension. The channel releases the event subscriptions together with the
 * player.
 */
final class ChannelDialogs implements Dialogs {
	private final ProtocolChannel channel;
	private final ClientScreens screens;
	private final ShownDialogs shown;
	private final ScreenInput input;

	ChannelDialogs(@NotNull ProtocolChannel channel, @Nullable Commands commands) {
		this(channel, commands, Clock.systemUTC());
	}

	ChannelDialogs(@NotNull ProtocolChannel channel, @Nullable Commands commands, @NotNull Clock clock) {
		this.channel = channel;
		this.screens = new ClientScreens(clock);
		this.shown = new ShownDialogs(screens);
		this.input = new ScreenInput(channel, commands, screens, shown);

		channel.subscribe(DialogsChannel.REGISTRY, shown::registry);
		channel.subscribe(DialogsChannel.SHOWN, dialog -> {
			synchronized (screens) {
				shown.open(dialog, screens.screen());
			}
		});
		channel.subscribe(DialogsChannel.CLEARED, ignored -> {
			synchronized (screens) {
				screens.clear();
			}
		});
		channel.subscribe(DialogsChannel.RESET, ignored -> {
			synchronized (screens) {
				screens.reset();
			}
		});
	}

	@Override
	public @NotNull Optional<Dialog> current() {
		synchronized (screens) {
			return Optional.ofNullable(screens.dialog());
		}
	}

	@Override
	public @NotNull Optional<CommandConfirmation> confirmation() {
		synchronized (screens) {
			return screens.screen() instanceof ConfirmScreen confirm ? Optional.of(confirm.confirmation()) : Optional.empty();
		}
	}

	@Override
	public boolean waitingForResponse() {
		synchronized (screens) {
			return screens.screen() instanceof WaitingScreen;
		}
	}

	@Override
	public @NotNull List<Dialog> history() {
		return shown.history();
	}

	@Override
	public @NotNull Dialog shown(@NotNull String title, @NotNull Duration timeout) {
		channel.await(() -> openTitled(title) != null, "show a dialog titled '" + title + "'", timeout);
		return Objects.requireNonNull(openTitled(title));
	}

	@Override
	public @NotNull DialogWatch watch() {
		return new Watch(new HistoryCursor<>(shown::history));
	}

	@Override
	public void closed(@NotNull Duration timeout) {
		channel.await(() -> current().isEmpty(), "close its dialog", timeout);
	}

	@Override
	public void press(@NotNull String button, @NotNull Map<String, DialogInputValue> inputs) {
		input.press(button, inputs);
	}

	@Override
	public void close() {
		input.close();
	}

	@Override
	public void confirm() {
		input.confirm();
	}

	@Override
	public void decline() {
		input.decline();
	}

	private @Nullable Dialog openTitled(String title) {
		Dialog dialog = current().orElse(null);
		return dialog != null && dialog.title().contains(title) ? dialog : null;
	}

	/**
	 * A watch over this player's dialog history, which waits through the player's channel.
	 */
	@RequiredArgsConstructor
	private final class Watch implements DialogWatch {
		private final @NotNull HistoryCursor<Dialog> cursor;

		@Override
		public @NotNull Dialog shown(@NotNull Predicate<Dialog> matcher, @NotNull Duration timeout) {
			channel.await(() -> cursor.find(matcher) != null, "show a matching dialog", timeout);
			return Objects.requireNonNull(cursor.take(matcher));
		}

		@Override
		public void neverShown(@NotNull Predicate<Dialog> matcher, @NotNull Duration duration) {
			try {
				channel.await(() -> cursor.find(matcher) != null, "show a matching dialog", duration);
			} catch (IllegalStateException quiet) {
				if (cursor.find(matcher) == null) return;
			}

			throw new IllegalStateException("Player was shown a dialog it must not be shown: "
					+ Objects.requireNonNull(cursor.find(matcher)).title());
		}

		@Override
		public @NotNull Expectation expectShown(@NotNull Predicate<Dialog> matcher) {
			return Expectation.of("show a matching dialog", () -> cursor.find(matcher) != null);
		}

		@Override
		public @NotNull List<Dialog> unread() {
			return cursor.unread();
		}
	}
}
