package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Asks the player to open a URL; nothing reaches the server.
 */
@Value
public class OpenUrlAction implements DialogAction {
	/**
	 * The URL, such as {@code https://example.com/rules}.
	 */
	@NotNull String url;
}
