package me.whereareiam.anvil.capability.dialogs.model.input;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * The value of a text field.
 */
@Value
public class TextValue implements DialogInputValue {
	/**
	 * The text, at most as long as the field accepts.
	 */
	@NotNull String text;
}
