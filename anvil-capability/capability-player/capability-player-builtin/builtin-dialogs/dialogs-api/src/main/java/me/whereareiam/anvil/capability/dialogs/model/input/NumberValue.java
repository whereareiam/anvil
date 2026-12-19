package me.whereareiam.anvil.capability.dialogs.model.input;

import lombok.Value;

/**
 * The value of a slider.
 */
@Value
public class NumberValue implements DialogInputValue {
	/**
	 * The number, between the slider's start and end.
	 */
	float number;
}
