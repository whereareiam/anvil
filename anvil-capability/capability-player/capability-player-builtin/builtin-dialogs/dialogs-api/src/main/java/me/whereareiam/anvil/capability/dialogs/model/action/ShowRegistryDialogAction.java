package me.whereareiam.anvil.capability.dialogs.model.action;

import lombok.Value;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Opens a dialog of the dialog registry by its name, which replaces the dialog the button belongs to; nothing reaches
 * the server.
 */
@Value
public class ShowRegistryDialogAction implements DialogAction {
	/**
	 * The dialog's registry name, such as {@code example:rules}.
	 */
	@NotNull Key name;
	/**
	 * The dialog, or {@code null} while Anvil has not found it in the registry the server sent.
	 */
	@Nullable Dialog dialog;
}
