package me.whereareiam.anvil.capability.dialogs.input.model;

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
