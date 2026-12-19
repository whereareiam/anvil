package me.whereareiam.anvil.capability.dialogs.model.action;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Puts a command into the chat input; nothing reaches the server.
 */
@Value
public class SuggestCommandAction implements DialogAction {
	/**
	 * The command, such as {@code /msg Alice }.
	 */
	@NotNull String command;
}
