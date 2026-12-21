package me.whereareiam.anvil.capability.dialogs;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.dialogs.model.DialogRegistry;
import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens.Screen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The dialogs a player was shown: every dialog its screens showed, kept across reconnects, and the last dialog registry
 * the server sent, through which a dialog the server referred to by registry ID and the registry dialogs its buttons
 * open are resolved.
 */
@RequiredArgsConstructor
final class ShownDialogs {
	private final @NotNull ClientScreens screens;
	private final CopyOnWriteArrayList<Dialog> history = new CopyOnWriteArrayList<>();
	private volatile DialogRegistry registry = new DialogRegistry(List.of());

	/**
	 * Takes the dialog registry the server sent last.
	 */
	void registry(@NotNull DialogRegistry update) {
		registry = update;
	}

	@NotNull List<Dialog> history() {
		return List.copyOf(history);
	}

	/**
	 * Shows a dialog from a screen, resolving registry references first, and records it. The caller holds the screens'
	 * monitor.
	 */
	void open(@NotNull Dialog dialog, @Nullable Screen from) {
		Dialog resolved = resolve(dialog);
		history.add(resolved);
		screens.show(resolved, from);
	}

	/**
	 * Finds the dialog an action opens, or {@code null} for an action that opens none.
	 *
	 * @throws IllegalArgumentException when the action opens a registry dialog the server did not send
	 */
	@Nullable Dialog opened(@Nullable DialogAction action) {
		if (action instanceof ShowDialogAction show) return show.dialog();
		if (!(action instanceof ShowRegistryDialogAction show)) return null;
		if (show.dialog() != null) return show.dialog();

		Dialog found = registry.find(show.name());
		if (found == null)
			throw new IllegalArgumentException("The button opens the registry dialog " + show.name()
					+ ", which the server did not send");

		return found;
	}

	/**
	 * Resolves a dialog the server referred to by registry ID, and the registry dialogs its buttons open, whose
	 * dialog-list buttons are labelled with the dialog's external title.
	 */
	private Dialog resolve(Dialog dialog) {
		DialogRegistry known = registry;
		Dialog resolved = dialog.registryId() == null || dialog.registryName() != null ? dialog : known.resolve(dialog);
		if (resolved.buttons().stream().noneMatch(button -> unresolved(button.action()))) return resolved;

		Dialog.DialogBuilder builder = resolved.toBuilder().clearButtons();
		for (DialogButton button : resolved.buttons())
			builder.button(resolved(button, known));

		return builder.build();
	}

	/**
	 * Resolves the registry dialog a button opens, labelling a dialog-list button with the dialog's external title.
	 */
	private static DialogButton resolved(DialogButton button, DialogRegistry known) {
		if (!(button.action() instanceof ShowRegistryDialogAction show) || show.dialog() != null) return button;

		Dialog target = known.find(show.name());
		if (target == null) return button;

		String label = button.label().equals(show.name().toString()) ? target.externalTitle() : button.label();

		return new DialogButton(label, new ShowRegistryDialogAction(show.name(), target), button.exit());
	}

	private static boolean unresolved(@Nullable DialogAction action) {
		return action instanceof ShowRegistryDialogAction show && show.dialog() == null;
	}
}
