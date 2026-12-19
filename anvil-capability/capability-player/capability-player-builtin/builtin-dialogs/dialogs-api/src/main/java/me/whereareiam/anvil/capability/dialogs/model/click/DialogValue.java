package me.whereareiam.anvil.capability.dialogs.model.click;

import lombok.Value;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import org.jetbrains.annotations.NotNull;

/**
 * The value of one input that a dynamic custom click submits.
 */
@Value
public class DialogValue {
	@NotNull String key;
	/**
	 * The value, whose kind decides its NBT type: a string for text and options, a byte for a checkbox and a float for a
	 * slider.
	 */
	@NotNull DialogInputValue value;
}
