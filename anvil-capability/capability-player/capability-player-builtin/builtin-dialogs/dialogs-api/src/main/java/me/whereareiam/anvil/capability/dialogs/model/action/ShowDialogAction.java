package me.whereareiam.anvil.capability.dialogs.model.action;

import lombok.Value;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import org.jetbrains.annotations.NotNull;

/**
 * Opens a dialog the action carries itself, which replaces the dialog the button belongs to; nothing reaches the
 * server.
 */
@Value
public class ShowDialogAction implements DialogAction {
	/**
	 * The dialog it opens.
	 */
	@NotNull Dialog dialog;
}
