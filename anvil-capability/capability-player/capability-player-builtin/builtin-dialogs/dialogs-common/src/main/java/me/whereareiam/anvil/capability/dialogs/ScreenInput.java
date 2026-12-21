package me.whereareiam.anvil.capability.dialogs;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.commands.Commands;
import me.whereareiam.anvil.capability.commands.type.CommandCheck;
import me.whereareiam.anvil.capability.dialogs.channel.DialogsChannel;
import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.click.CommandConfirmation;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogClick;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.ConfirmScreen;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.DialogScreen;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.Screen;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.WaitingScreen;
import me.whereareiam.anvil.capability.dialogs.screen.DialogPress;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * What the test does on the player's screens: presses a dialog's button, closes the screen with Escape, and confirms
 * or declines a command confirmation. Each moves the player's {@link ClientScreens} as it moves the client's, under
 * the screens' monitor, and sends what the client sends to the worker's dialogs extension outside it. Commands are
 * checked through the player's {@link Commands}, if it has them.
 */
@RequiredArgsConstructor
final class ScreenInput {
	private final @NotNull ProtocolChannel channel;
	private final @Nullable Commands commands;
	private final @NotNull ClientScreens screens;
	private final @NotNull ShownDialogs shown;

	void press(@NotNull String button, @NotNull Map<String, DialogInputValue> inputs) {
		DialogScreen open;
		DialogButton pressed;
		Screen next;
		synchronized (screens) {
			open = openDialog();
			Dialog dialog = open.dialog();
			pressed = dialog.buttons().stream()
					.filter(candidate -> candidate.label().equals(button))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException("The open dialog '" + dialog.title() + "' has no button '" + button
							+ "'; buttons: " + dialog.buttons().stream().map(DialogButton::label).toList()));
			next = screens.after(open, dialog.afterAction());
		}
		run(open, pressed.action(), inputs, next);
	}

	void close() {
		DialogScreen open;
		synchronized (screens) {
			switch (screens.screen()) {
				case DialogScreen dialog -> open = dialog;
				case WaitingScreen waiting -> {
					if (!screens.canLeave(waiting))
						throw new IllegalStateException("The waiting screen allows going back "
								+ ClientScreens.WAITING_BACK_DELAY.toSeconds() + " seconds after it appeared");
					screens.set(waiting.previous());
					return;
				}
				case ConfirmScreen confirm -> {
					screens.set(confirm.declined());
					return;
				}
				case null -> throw new IllegalStateException("Player has no screen open");
			}
			if (!open.dialog().closeWithEscape())
				throw new IllegalStateException("The open dialog '" + open.dialog().title() + "' cannot be closed with Escape");
		}

		DialogAction exit = open.dialog().buttons().stream()
				.filter(DialogButton::exit)
				.findFirst()
				.map(DialogButton::action)
				.orElse(null);
		run(open, exit, Map.of(), open.previous());
	}

	void confirm() {
		CommandConfirmation confirmation;
		synchronized (screens) {
			ConfirmScreen confirm = openConfirmation();
			confirmation = confirm.confirmation();
			screens.set(confirm.confirmed());
		}
		if (confirmation.reason() != CommandCheck.SIGNATURE_REQUIRED)
			channel.request(DialogsChannel.CLICK, DialogClick.command(confirmation.command()));
	}

	void decline() {
		synchronized (screens) {
			screens.set(openConfirmation().declined());
		}
	}

	/**
	 * Runs a button's action from the open dialog as the client's dialog screen does. The client shows the screen
	 * the button leads to before the server can answer what it sends, so the screens change before anything is sent;
	 * requests to the worker run outside the lock that events take.
	 */
	private void run(
			DialogScreen open,
			@Nullable DialogAction action,
			Map<String, DialogInputValue> inputs,
			@Nullable Screen next
	) {
		DialogClick click = DialogPress.click(action, open.dialog().inputs(), inputs);
		Dialog opened = shown.opened(action);
		if (opened != null) {
			Dialog nested = opened.toBuilder().configuration(open.dialog().configuration()).build();
			synchronized (screens) {
				still(open);
				shown.open(nested, next);
			}
			return;
		}
		if (click == null || click.command() == null) {
			synchronized (screens) {
				still(open);
				screens.set(next);
			}
			if (click != null) channel.request(DialogsChannel.CLICK, click);
			return;
		}

		runCommand(open, click, next);
	}

	/**
	 * Runs a button's command as the client does: not at all during configuration, else after checking it against
	 * the command tree, asking for confirmation when the check finds an issue.
	 */
	private void runCommand(DialogScreen open, DialogClick click, @Nullable Screen next) {
		if (open.dialog().configuration()) return;
		if (commands == null)
			throw new IllegalStateException("The button runs a command, which the client checks against its command tree first; "
					+ "install the Commands capability to press it");

		CommandCheck check = commands.check(click.command());
		synchronized (screens) {
			still(open);
			if (check != CommandCheck.NO_ISSUES) {
				screens.confirm(click.command(), check, next);
				return;
			}

			screens.set(next);
		}
		channel.request(DialogsChannel.CLICK, click);
	}

	private void still(DialogScreen open) {
		if (screens.screen() != open) throw new IllegalStateException("The server replaced the dialog '" + open.dialog().title()
				+ "' while its button was pressed");
	}

	private DialogScreen openDialog() {
		if (screens.screen() instanceof DialogScreen open) return open;
		throw new IllegalStateException("Player has no dialog open");
	}

	private ConfirmScreen openConfirmation() {
		if (screens.screen() instanceof ConfirmScreen confirm) return confirm;
		throw new IllegalStateException("Player has no command confirmation open");
	}
}
