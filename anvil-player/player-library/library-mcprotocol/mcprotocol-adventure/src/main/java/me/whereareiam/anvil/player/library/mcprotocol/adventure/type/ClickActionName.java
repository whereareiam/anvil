package me.whereareiam.anvil.player.library.mcprotocol.adventure.type;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The click actions of a text component that the protocol knows, by the name Adventure gives each action. Adventure
 * keeps these names while the type of its actions changes between its releases, so a translation reads an action by
 * its name instead of by Adventure's constant.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum ClickActionName {
	/**
	 * Opens a URL.
	 */
	OPEN_URL("open_url"),
	/**
	 * Opens a file of the client's machine, which only the client itself writes.
	 */
	OPEN_FILE("open_file"),
	/**
	 * Runs a command.
	 */
	RUN_COMMAND("run_command"),
	/**
	 * Puts a command in the chat input.
	 */
	SUGGEST_COMMAND("suggest_command"),
	/**
	 * Turns a book's page.
	 */
	CHANGE_PAGE("change_page"),
	/**
	 * Copies a text to the clipboard.
	 */
	COPY_TO_CLIPBOARD("copy_to_clipboard"),
	/**
	 * Shows a dialog.
	 */
	SHOW_DIALOG("show_dialog"),
	/**
	 * Sends the server a custom payload.
	 */
	CUSTOM("custom");

	private final String serializedName;

	/**
	 * Returns the action Adventure names.
	 *
	 * @param serializedName Adventure's name of the action, such as {@code run_command}
	 * @return the action, or {@code null} for an action the protocol does not know
	 */
	public static @Nullable ClickActionName named(@NotNull String serializedName) {
		for (ClickActionName action : values())
			if (action.serializedName.equals(serializedName)) return action;

		return null;
	}
}
