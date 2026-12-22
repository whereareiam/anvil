package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * An action of a type this Anvil version does not know, which cannot be pressed.
 */
@Value
public class UnknownAction implements DialogAction {
	/**
	 * The action's type as the server named it.
	 */
	@NotNull Key type;
}
