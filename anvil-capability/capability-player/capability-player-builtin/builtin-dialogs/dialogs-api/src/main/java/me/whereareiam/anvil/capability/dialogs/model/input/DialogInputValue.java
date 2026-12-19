package me.whereareiam.anvil.capability.dialogs.model.input;

import org.jetbrains.annotations.NotNull;

/**
 * The value of a dialog input, of the kind its {@code DialogInputType} holds: the text of a text field, whether a
 * checkbox is checked, the option a button cycling through options selects, or the number of a slider. A value of
 * another kind than its input's is refused when the dialog is pressed.
 *
 * <pre>{@code
 * dialogs.press("Save", Map.of(
 *         "name", DialogInputValue.text("Alice"),
 *         "public", DialogInputValue.toggle(true),
 *         "colour", DialogInputValue.choice("red"),
 *         "volume", DialogInputValue.number(0.5F)));
 * }</pre>
 */
public sealed interface DialogInputValue permits TextValue, ToggleValue, ChoiceValue, NumberValue {
	/**
	 * Returns the value of a text field.
	 *
	 * @param text the text
	 * @return the value
	 */
	static @NotNull TextValue text(@NotNull String text) {
		return new TextValue(text);
	}

	/**
	 * Returns the value of a checkbox.
	 *
	 * @param checked whether the checkbox is checked
	 * @return the value
	 */
	static @NotNull ToggleValue toggle(boolean checked) {
		return new ToggleValue(checked);
	}

	/**
	 * Returns the value of a button cycling through options.
	 *
	 * @param option the ID of the selected option
	 * @return the value
	 */
	static @NotNull ChoiceValue choice(@NotNull String option) {
		return new ChoiceValue(option);
	}

	/**
	 * Returns the value of a slider.
	 *
	 * @param number the number, between the slider's start and end
	 * @return the value
	 */
	static @NotNull NumberValue number(float number) {
		return new NumberValue(number);
	}
}
