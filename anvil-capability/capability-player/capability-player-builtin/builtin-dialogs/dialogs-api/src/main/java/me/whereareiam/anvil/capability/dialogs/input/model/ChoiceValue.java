package me.whereareiam.anvil.capability.dialogs.input.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * The value of a button cycling through options.
 */
@Value
public class ChoiceValue implements DialogInputValue {
	/**
	 * The ID of the selected option.
	 */
	@NotNull String option;
}
