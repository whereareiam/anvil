package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Copies text to the clipboard; nothing reaches the server.
 */
@Value
public class CopyToClipboardAction implements DialogAction {
	/**
	 * The text it copies.
	 */
	@NotNull String value;
}
