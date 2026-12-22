package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * Sends the server a custom click with the action's ID, whose payload holds the value of every input under its key, on
 * top of the additions the action declared. The additions stay in the player's worker, which gives the action a handle
 * unique for the player; the click names the action by it.
 */
@Value
public class DynamicCustomAction implements DialogAction {
	/**
	 * The custom click's ID, such as {@code example:submit}.
	 */
	@NotNull Key id;
	/**
	 * The handle the click names the action by, which the worker keeps the additions under while the dialog is shown or
	 * the registry is current.
	 */
	long handle;
}
