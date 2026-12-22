package me.whereareiam.anvil.player.api.text.click.model;

import lombok.Value;

/**
 * Turns a book to a page.
 */
@Value
public class ChangePageClick implements TextClick {
	/**
	 * The page, counted from one.
	 */
	int page;
}
