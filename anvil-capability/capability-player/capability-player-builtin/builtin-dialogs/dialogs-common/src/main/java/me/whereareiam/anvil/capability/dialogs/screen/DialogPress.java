package me.whereareiam.anvil.capability.dialogs.screen;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.capability.dialogs.model.action.ChangePageAction;
import me.whereareiam.anvil.capability.dialogs.model.action.CopyToClipboardAction;
import me.whereareiam.anvil.capability.dialogs.model.action.CustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicCustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicRunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.OpenUrlAction;
import me.whereareiam.anvil.capability.dialogs.model.action.RunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.SuggestCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.UnknownAction;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogClick;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogValue;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.input.ChoiceValue;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.model.input.NumberValue;
import me.whereareiam.anvil.capability.dialogs.model.input.TextValue;
import me.whereareiam.anvil.capability.dialogs.model.input.ToggleValue;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a pressed dialog button into what the client sends for it, as the Minecraft client does: it fills the
 * dialog's inputs, checks each value against its input and builds the command or custom click of the button's
 * action.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DialogPress {
	private static final Pattern MACRO = Pattern.compile("\\$\\(([a-zA-Z0-9_]+)\\)");

	/**
	 * Builds the click a button's action sends.
	 *
	 * @param action the pressed button's action, or {@code null} for a button without one
	 * @param inputs the dialog's inputs
	 * @param values values by input key; inputs left out keep their initial value
	 * @return the click to send, or {@code null} when the action sends nothing to the server, which includes opening
	 * another dialog
	 * @throws IllegalArgumentException when a value does not fit its input, a key names no input, a template names an
	 *                                  input the dialog does not have, or the action's type is unknown
	 */
	public static @Nullable DialogClick click(
			@Nullable DialogAction action,
			@NotNull List<DialogInput> inputs,
			@NotNull Map<String, DialogInputValue> values
	) {
		Map<String, Filled> filled = fill(inputs, values);
		if (action == null) return null;

		return switch (action) {
			case RunCommandAction run -> DialogClick.command(withoutSlash(run.command()));
			case DynamicRunCommandAction run -> DialogClick.command(withoutSlash(substitute(run.template(), filled)));
			case CustomAction custom -> DialogClick.custom(custom.handle(), List.of());
			case DynamicCustomAction custom -> DialogClick.custom(custom.handle(), filled.values().stream()
					.map(Filled::value)
					.toList());
			case SuggestCommandAction ignored -> null;
			case OpenUrlAction ignored -> null;
			case CopyToClipboardAction ignored -> null;
			case ChangePageAction ignored -> null;
			case ShowDialogAction ignored -> null;
			case ShowRegistryDialogAction ignored -> null;
			case UnknownAction unknown -> throw new IllegalArgumentException("The button runs the action "
					+ unknown.type() + ", which Anvil does not know");
		};
	}

	private static Map<String, Filled> fill(List<DialogInput> inputs, Map<String, DialogInputValue> values) {
		Map<String, DialogInput> byKey = new LinkedHashMap<>();
		for (DialogInput input : inputs) byKey.put(input.key(), input);
		for (String key : values.keySet())
			if (!byKey.containsKey(key))
				throw new IllegalArgumentException("The dialog has no input " + key + "; inputs: " + byKey.keySet());

		Map<String, Filled> filled = new LinkedHashMap<>();
		for (DialogInput input : inputs) {
			if (input.type() == DialogInputType.OTHER) {
				if (values.containsKey(input.key()))
					throw new IllegalArgumentException("Input " + input.key() + " has a type Anvil does not know");
				continue;
			}

			DialogInputValue value = values.containsKey(input.key()) ? values.get(input.key()) : input.initial();
			if (value == null) throw new IllegalArgumentException("Input " + input.key() + " has no initial value and was given none");

			filled.put(input.key(), new Filled(input, check(input, value)));
		}

		return filled;
	}

	private static DialogValue check(DialogInput input, DialogInputValue value) {
		if (!input.type().holds(value))
			throw new IllegalArgumentException("Input " + input.key() + " of type " + input.type() + " does not hold "
					+ value);

		switch (value) {
			case TextValue text -> {
				if (input.maxLength() != null && text.text().length() > input.maxLength())
					throw new IllegalArgumentException("Input " + input.key() + " accepts at most " + input.maxLength()
							+ " characters");
			}
			case ChoiceValue choice -> {
				if (input.options().stream().map(DialogOption::id).noneMatch(choice.option()::equals))
					throw new IllegalArgumentException("Input " + input.key() + " has no option " + choice.option());
			}
			case NumberValue number -> checkNumber(input, number.number());
			case ToggleValue ignored -> {
			}
		}

		return new DialogValue(input.key(), value);
	}

	private static void checkNumber(DialogInput input, float number) {
		float start = input.start() == null ? Float.NEGATIVE_INFINITY : input.start();
		float end = input.end() == null ? Float.POSITIVE_INFINITY : input.end();
		if (number < Math.min(start, end) || number > Math.max(start, end))
			throw new IllegalArgumentException("Input " + input.key() + " accepts numbers from " + start + " to " + end
					+ ", not " + number);
	}

	private static String substitute(String template, Map<String, Filled> filled) {
		Matcher macro = MACRO.matcher(template);
		StringBuilder command = new StringBuilder();
		while (macro.find()) {
			Filled input = filled.get(macro.group(1));
			if (input == null)
				throw new IllegalArgumentException("The template " + template + " names the input " + macro.group(1)
						+ ", which the dialog does not have");
			macro.appendReplacement(command, Matcher.quoteReplacement(input.substitution()));
		}
		macro.appendTail(command);

		return command.toString();
	}

	private static String withoutSlash(String command) {
		return command.startsWith("/") ? command.substring(1) : command;
	}

	private record Filled(DialogInput input, DialogValue value) {
		String substitution() {
			return switch (value.value()) {
				case ToggleValue toggle -> toggle.checked()
						? orDefault(input.onTrue(), Boolean.toString(true))
						: orDefault(input.onFalse(), Boolean.toString(false));
				case NumberValue number -> number(number.number());
				case TextValue text -> text.text();
				case ChoiceValue choice -> choice.option();
			};
		}

		private static String orDefault(@Nullable String text, String fallback) {
			return text == null ? fallback : text;
		}

		private static String number(float value) {
			if (value == Math.rint(value) && !Float.isInfinite(value)) return Long.toString((long) value);
			return Float.toString(value);
		}
	}
}
