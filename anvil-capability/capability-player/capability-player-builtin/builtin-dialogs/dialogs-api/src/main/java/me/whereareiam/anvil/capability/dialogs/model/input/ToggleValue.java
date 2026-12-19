package me.whereareiam.anvil.capability.dialogs.model.input;

import lombok.Value;

/**
 * The value of a checkbox.
 */
@Value
public class ToggleValue implements DialogInputValue {
	/**
	 * Whether the checkbox is checked.
	 */
	boolean checked;
}
