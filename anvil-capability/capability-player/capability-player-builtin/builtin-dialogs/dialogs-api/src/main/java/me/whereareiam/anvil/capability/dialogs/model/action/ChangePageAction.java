package me.whereareiam.anvil.capability.dialogs.model.action;

import lombok.Value;

/**
 * Turns a book page; nothing reaches the server.
 */
@Value
public class ChangePageAction implements DialogAction {
	/**
	 * The page it turns to.
	 */
	int page;
}
