package me.whereareiam.anvil.capability.dialogs.input.model;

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
