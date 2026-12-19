package me.whereareiam.anvil.capability.dialogs.screen;

import me.whereareiam.anvil.capability.dialogs.model.action.CustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicCustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicRunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.OpenUrlAction;
import me.whereareiam.anvil.capability.dialogs.model.action.RunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.UnknownAction;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogClick;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogValue;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DialogPressTest {
	private static final List<DialogInput> INPUTS = List.of(
			DialogInput.builder().key("password").type(DialogInputType.TEXT).label("Password")
					.initial(DialogInputValue.text("")).maxLength(8).build(),
			DialogInput.builder().key("remember").type(DialogInputType.BOOLEAN).label("Remember")
					.initial(DialogInputValue.toggle(false)).onTrue("yes").onFalse("no").build(),
			DialogInput.builder().key("amount").type(DialogInputType.NUMBER_RANGE).label("Amount")
					.initial(DialogInputValue.number(5)).start(0F).end(10F).build(),
			DialogInput.builder().key("mode").type(DialogInputType.SINGLE_OPTION).label("Mode")
					.initial(DialogInputValue.choice("easy"))
					.option(new DialogOption("easy", "Easy", true)).option(new DialogOption("hard", "Hard", false)).build(),
			DialogInput.builder().key("colour").type(DialogInputType.OTHER).label("").build()
	);

	@Test
	void fillsCommandTemplatesWithEveryKindOfValue() {
		DialogAction register = new DynamicRunCommandAction("/register $(password) $(remember) $(amount) $(mode)");
		DialogAction set = new DynamicRunCommandAction("set $(amount) $(remember)");

		assertEquals(DialogClick.command("register Pass 1$ yes 5 easy"), DialogPress.click(register, INPUTS, Map.of(
				"password", DialogInputValue.text("Pass 1$"),
				"remember", DialogInputValue.toggle(true))));
		assertEquals(DialogClick.command("set 2.5 no"), DialogPress.click(set, INPUTS, Map.of(
				"amount", DialogInputValue.number(2.5F),
				"mode", DialogInputValue.choice("hard"))));
	}

	@Test
	void runsStaticCommandsWithoutTheirSlash() {
		assertEquals(DialogClick.command("hub"), DialogPress.click(new RunCommandAction("/hub"), INPUTS, Map.of()));
	}

	@Test
	void namesTheCustomActionAndSendsEveryInputValueWithADynamicOne() {
		DialogAction submit = new DynamicCustomAction(Key.of("example", "submit"), 4);
		DialogAction ping = new CustomAction(Key.of("example", "ping"), 5);

		assertEquals(DialogClick.custom(4, List.of(
				new DialogValue("password", DialogInputValue.text("secret")),
				new DialogValue("remember", DialogInputValue.toggle(false)),
				new DialogValue("amount", DialogInputValue.number(5)),
				new DialogValue("mode", DialogInputValue.choice("easy"))
		)), DialogPress.click(submit, INPUTS, Map.of("password", DialogInputValue.text("secret"))));
		assertEquals(DialogClick.custom(5, List.of()), DialogPress.click(ping, INPUTS, Map.of()));
	}

	@Test
	void sendsNothingForClientSideActionsButtonsWithoutOneAndNestedDialogs() {
		assertNull(DialogPress.click(null, INPUTS, Map.of()));
		assertNull(DialogPress.click(new OpenUrlAction("https://example.com"), INPUTS, Map.of()));
		assertNull(DialogPress.click(new ShowRegistryDialogAction(Key.of("example", "rules"), null), INPUTS, Map.of()));
	}

	@Test
	void refusesValuesTheInputsDoNotAccept() {
		DialogAction go = new DynamicRunCommandAction("go $(missing)");

		assertEquals("The dialog has no input name; inputs: [password, remember, amount, mode, colour]",
				refusal(go, Map.of("name", DialogInputValue.text("Alice"))));
		assertEquals("Input password accepts at most 8 characters",
				refusal(go, Map.of("password", DialogInputValue.text("too long secret"))));
		assertEquals("Input remember of type BOOLEAN does not hold TextValue(text=yes)",
				refusal(go, Map.of("remember", DialogInputValue.text("yes"))));
		assertEquals("Input amount accepts numbers from 0.0 to 10.0, not 11.0",
				refusal(go, Map.of("amount", DialogInputValue.number(11))));
		assertEquals("Input mode has no option expert", refusal(go, Map.of("mode", DialogInputValue.choice("expert"))));
		assertEquals("Input colour has a type Anvil does not know",
				refusal(go, Map.of("colour", DialogInputValue.choice("red"))));
		assertEquals("The template go $(missing) names the input missing, which the dialog does not have",
				refusal(go, Map.of()));
		assertEquals("The button runs the action example:wave, which Anvil does not know",
				refusal(new UnknownAction(Key.of("example", "wave")), Map.of()));
	}

	private static String refusal(DialogAction action, Map<String, DialogInputValue> values) {
		return assertThrows(IllegalArgumentException.class, () -> DialogPress.click(action, INPUTS, values)).getMessage();
	}
}
