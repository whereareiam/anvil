package me.whereareiam.anvil.capability.dialogs.type;

import me.whereareiam.anvil.capability.dialogs.model.input.ChoiceValue;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.model.input.NumberValue;
import me.whereareiam.anvil.capability.dialogs.model.input.TextValue;
import me.whereareiam.anvil.capability.dialogs.model.input.ToggleValue;
import org.jetbrains.annotations.NotNull;

/**
 * Kind of a dialog input and the kind of {@link DialogInputValue} it holds.
 */
public enum DialogInputType {
	/**
	 * A text field; its value is a {@link TextValue}.
	 */
	TEXT,
	/**
	 * A checkbox; its value is a {@link ToggleValue}.
	 */
	BOOLEAN,
	/**
	 * A button cycling through options; its value is a {@link ChoiceValue}, the ID of the selected option.
	 */
	SINGLE_OPTION,
	/**
	 * A slider; its value is a {@link NumberValue} between the input's start and end.
	 */
	NUMBER_RANGE,
	/**
	 * An input type this Anvil version does not know; it cannot be given a value.
	 */
	OTHER;

	/**
	 * Tells whether an input of this type holds a value of the value's kind.
	 *
	 * @param value a value
	 * @return whether the value is of the kind this type holds; never for {@link #OTHER}
	 */
	public boolean holds(@NotNull DialogInputValue value) {
		return switch (value) {
			case TextValue ignored -> this == TEXT;
			case ToggleValue ignored -> this == BOOLEAN;
			case ChoiceValue ignored -> this == SINGLE_OPTION;
			case NumberValue ignored -> this == NUMBER_RANGE;
		};
	}
}
