package me.whereareiam.anvil.capability.dialogs;

import me.whereareiam.anvil.api.model.player.Expectation;
import me.whereareiam.anvil.capability.commands.Commands;
import me.whereareiam.anvil.capability.commands.model.CommandTree;
import me.whereareiam.anvil.capability.commands.type.CommandCheck;
import me.whereareiam.anvil.capability.dialogs.channel.DialogsChannel;
import me.whereareiam.anvil.capability.dialogs.model.DialogRegistry;
import me.whereareiam.anvil.capability.dialogs.model.action.CustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicRunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.RunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.click.CommandConfirmation;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogClick;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.dialog.RegistryDialog;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.screen.ClientScreens;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.capability.dialogs.type.DialogType;
import me.whereareiam.anvil.player.api.channel.TestProtocolChannel;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.threeten.extra.MutableClock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelDialogsTest {
	private static final Duration TIMEOUT = Duration.ofSeconds(3);

	private final TestProtocolChannel channel = new TestProtocolChannel(Set.of(DialogsChannel.ID));
	private final RecordingCommands commands = new RecordingCommands();

	ChannelDialogsTest() {
		channel.answer(DialogsChannel.CLICK, click -> null);
	}

	@Test
	void keepsEveryShownDialogAndTheOpenOneUntilTheServerClearsIt() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		assertEquals(Optional.empty(), dialogs.current());

		Dialog first = notice("First");
		Dialog second = notice("Second");
		channel.publish(DialogsChannel.SHOWN, first);
		channel.publish(DialogsChannel.SHOWN, second);

		assertEquals(Optional.of(second), dialogs.current());
		assertEquals(List.of(first, second), dialogs.history());
		assertThrows(UnsupportedOperationException.class, () -> dialogs.history().add(first));

		channel.publish(DialogsChannel.CLEARED, null);
		assertEquals(Optional.empty(), dialogs.current());
		dialogs.closed(TIMEOUT);
	}

	@Test
	void waitsForTheOpenDialogByTitle() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		channel.publish(DialogsChannel.SHOWN, notice("Identica: Log in"));

		assertEquals("Identica: Log in", dialogs.shown("Log in").title());
		assertEquals("Player did not show a dialog titled 'Register'",
				assertThrows(IllegalStateException.class, () -> dialogs.shown("Register", TIMEOUT)).getMessage());
		assertEquals(
				"Player did not close its dialog",
				assertThrows(IllegalStateException.class, () -> dialogs.closed(TIMEOUT)).getMessage()
		);
	}

	@Test
	void watchesOnlyDialogsShownSinceItAndFailsOnAForbiddenOne() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		channel.publish(DialogsChannel.SHOWN, notice("Log in"));
		DialogWatch shown = dialogs.watch();
		Predicate<Dialog> login = dialog -> dialog.title().equals("Log in");
		Expectation again = shown.expectShown(login);

		shown.neverShown(login, TIMEOUT);
		assertFalse(again.met());
		assertEquals("Player did not show a matching dialog",
				assertThrows(IllegalStateException.class, () -> shown.shown(login, TIMEOUT)).getMessage());

		Dialog second = notice("Log in");
		channel.publish(DialogsChannel.SHOWN, second);
		assertTrue(again.met());
		assertEquals(List.of(second), shown.unread());
		assertEquals("Player was shown a dialog it must not be shown: Log in",
				assertThrows(IllegalStateException.class, () -> shown.neverShown(login, TIMEOUT)).getMessage());
		assertSame(second, shown.shown(login, TIMEOUT));
		assertEquals(List.of(), shown.unread());
		shown.neverShown(login, TIMEOUT);
	}

	@Test
	void runsADynamicCommandWithTheInputsFilledAndClosesTheDialog() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		channel.publish(DialogsChannel.SHOWN, form(new DynamicRunCommandAction(
				"/register $(password) $(remember) $(amount) $(mode)"), DialogAfterAction.CLOSE));

		dialogs.press("Submit", Map.of(
				"password", DialogInputValue.text("Pass 1$"),
				"remember", DialogInputValue.toggle(true)));

		assertEquals(List.of(DialogClick.command("register Pass 1$ yes 5 easy")), channel.payloads());
		assertEquals(Optional.empty(), dialogs.current());
	}

	@Test
	void refusesButtonsItCannotPress() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		assertEquals("Player has no dialog open", assertThrows(IllegalStateException.class, () -> dialogs.press("Submit")).getMessage());

		channel.publish(DialogsChannel.SHOWN,
				form(new ShowRegistryDialogAction(Key.of("example", "missing"), null), DialogAfterAction.CLOSE));
		assertEquals("The open dialog 'Form' has no button 'Cancel'; buttons: [Submit]",
				assertThrows(IllegalStateException.class, () -> dialogs.press("Cancel")).getMessage());
		assertEquals("The button opens the registry dialog example:missing, which the server did not send",
				assertThrows(IllegalArgumentException.class, () -> dialogs.press("Submit")).getMessage());
	}

	@Test
	void closesWithEscapeByPressingTheExitButton() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog confirmation = Dialog.builder()
				.type(DialogType.CONFIRMATION)
				.typeKey(Key.minecraft("confirmation"))
				.title("Leave?")
				.externalTitle("Leave?")
				.button(new DialogButton("Yes", new RunCommandAction("/leave"), false))
				.button(new DialogButton("No", new RunCommandAction("stay"), true))
				.closeWithEscape(true)
				.afterAction(DialogAfterAction.NONE)
				.build();
		channel.publish(DialogsChannel.SHOWN, confirmation);

		dialogs.close();

		assertEquals(List.of(DialogClick.command("stay")), channel.payloads());
		assertEquals(Optional.empty(), dialogs.current());
	}

	@Test
	void refusesToCloseADialogThatEscapeCannotClose() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		channel.publish(DialogsChannel.SHOWN, form(new RunCommandAction("go"), DialogAfterAction.CLOSE));

		assertEquals("The open dialog 'Form' cannot be closed with Escape",
				assertThrows(IllegalStateException.class, dialogs::close).getMessage());
		assertEquals(List.of(), channel.payloads());
	}

	@Test
	void keepsADialogTheServerShowedWhileAButtonWasPressed() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog next = notice("Next");
		channel.answer(DialogsChannel.CLICK, click -> {
			channel.publish(DialogsChannel.SHOWN, next);
			return null;
		});
		channel.publish(DialogsChannel.SHOWN, form(new RunCommandAction("go"), DialogAfterAction.CLOSE));

		dialogs.press("Submit");

		assertEquals(Optional.of(next), dialogs.current());
	}

	@Test
	void asksBeforeACommandTheClientCannotCheckAndRunsItWhenConfirmed() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog form = form(new RunCommandAction("/missing command"), DialogAfterAction.CLOSE);
		channel.publish(DialogsChannel.SHOWN, form);
		commands.result = CommandCheck.PARSE_ERRORS;

		dialogs.press("Submit");

		assertEquals(List.of("missing command"), commands.checked);
		assertEquals(List.of(), channel.payloads());
		assertEquals(Optional.of(new CommandConfirmation("missing command", CommandCheck.PARSE_ERRORS)), dialogs.confirmation());
		assertEquals(Optional.empty(), dialogs.current());

		dialogs.decline();
		assertEquals(Optional.of(form), dialogs.current());

		dialogs.press("Submit");
		dialogs.confirm();
		assertEquals(List.of(DialogClick.command("missing command")), channel.payloads());
		assertEquals(Optional.empty(), dialogs.current());
		assertEquals(Optional.empty(), dialogs.confirmation());
	}

	@Test
	void needsCommandsOnlyForButtonsThatRunACommand() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, null);
		Dialog form = form(new RunCommandAction("login secret"), DialogAfterAction.CLOSE);
		channel.publish(DialogsChannel.SHOWN, form);

		assertEquals("The button runs a command, which the client checks against its command tree first; install the Commands "
				+ "capability to press it", assertThrows(IllegalStateException.class, () -> dialogs.press("Submit")).getMessage());
		assertEquals(Optional.of(form), dialogs.current());

		channel.publish(
				DialogsChannel.SHOWN,
				form(new CustomAction(Key.of("example", "ping"), 7), DialogAfterAction.CLOSE)
		);
		dialogs.press("Submit");
		assertEquals(List.of(DialogClick.custom(7, List.of())), channel.payloads());
	}

	@Test
	void neverSendsACommandWithASignedArgument() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		channel.publish(
				DialogsChannel.SHOWN,
				form(new RunCommandAction("msg Bob hello"), DialogAfterAction.CLOSE)
		);
		commands.result = CommandCheck.SIGNATURE_REQUIRED;

		dialogs.press("Submit");
		assertEquals(CommandCheck.SIGNATURE_REQUIRED, dialogs.confirmation().orElseThrow().reason());
		dialogs.confirm();

		assertEquals(List.of(), channel.payloads());
		assertEquals(Optional.empty(), dialogs.confirmation());
	}

	@Test
	void runsNoCommandsFromADialogShownDuringConfiguration() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog form = form(new RunCommandAction("login secret"), DialogAfterAction.CLOSE).toBuilder()
				.configuration(true)
				.build();
		channel.publish(DialogsChannel.SHOWN, form);

		dialogs.press("Submit");

		assertEquals(List.of(), commands.checked);
		assertEquals(List.of(), channel.payloads());
		assertEquals(Optional.of(form), dialogs.current());
	}

	@Test
	void opensANestedDialogInPlaceOfTheOpenOneAndReturnsBelowIt() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog rules = notice("Rules");
		Dialog form = form(new ShowDialogAction(rules), DialogAfterAction.NONE);
		channel.publish(DialogsChannel.SHOWN, form);

		dialogs.press("Submit");

		assertEquals(Optional.of(rules), dialogs.current());
		assertEquals(List.of(form, rules), dialogs.history());
		dialogs.close();
		assertEquals(Optional.empty(), dialogs.current());
	}

	@Test
	void resolvesRegistryDialogsTheServerSentDuringConfiguration() {
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands);
		Dialog rules = notice("Rules").toBuilder().externalTitle("Server rules").build();
		channel.publish(DialogsChannel.REGISTRY, new DialogRegistry(List.of(
				new RegistryDialog(Key.minecraft("server_links"), null),
				new RegistryDialog(Key.of("example", "rules"), rules)
		)));

		channel.publish(DialogsChannel.SHOWN, Dialog.builder().registryId(1).title("").externalTitle("")
				.afterAction(DialogAfterAction.CLOSE).build());
		assertEquals(rules.toBuilder().registryId(1).registryName(Key.of("example", "rules")).build(),
				dialogs.current().orElseThrow());

		channel.publish(DialogsChannel.SHOWN, Dialog.builder().registryId(0).title("").externalTitle("")
				.afterAction(DialogAfterAction.CLOSE).build());
		assertEquals(Key.minecraft("server_links"), dialogs.current().orElseThrow().registryName());

		channel.publish(DialogsChannel.SHOWN, Dialog.builder()
				.type(DialogType.DIALOG_LIST)
				.typeKey(Key.minecraft("dialog_list"))
				.title("Menu")
				.externalTitle("Menu")
				.button(new DialogButton("example:rules", new ShowRegistryDialogAction(Key.of("example", "rules"), null), false))
				.closeWithEscape(true)
				.afterAction(DialogAfterAction.CLOSE)
				.build());
		assertEquals(List.of("Server rules"), dialogs.current().orElseThrow().buttons().stream().map(DialogButton::label).toList());
		dialogs.press("Server rules");
		assertEquals(Key.of("example", "rules"), dialogs.current().orElseThrow().registryName());
	}

	@Test
	void followsTheScreensTheClientShows() {
		MutableClock clock = MutableClock.epochUTC();
		ChannelDialogs dialogs = new ChannelDialogs(channel, commands, clock);
		channel.publish(
				DialogsChannel.SHOWN,
				form(new CustomAction(Key.of("example", "wait"), 8), DialogAfterAction.WAIT_FOR_RESPONSE)
		);

		dialogs.press("Submit");
		assertTrue(dialogs.waitingForResponse());
		assertEquals("The waiting screen allows going back 5 seconds after it appeared",
				assertThrows(IllegalStateException.class, dialogs::close).getMessage());
		clock.add(ClientScreens.WAITING_BACK_DELAY);
		dialogs.close();
		assertFalse(dialogs.waitingForResponse());

		channel.publish(DialogsChannel.SHOWN, notice("First"));
		channel.publish(DialogsChannel.RESET, null);
		assertEquals(Optional.empty(), dialogs.current());
		assertEquals("Player has no screen open", assertThrows(IllegalStateException.class, dialogs::close).getMessage());
	}

	private static Dialog notice(String title) {
		return Dialog.builder()
				.type(DialogType.NOTICE)
				.typeKey(Key.minecraft("notice"))
				.title(title)
				.externalTitle(title)
				.button(new DialogButton("gui.ok", null, true))
				.closeWithEscape(true)
				.afterAction(DialogAfterAction.CLOSE)
				.build();
	}

	private static Dialog form(DialogAction action, DialogAfterAction afterAction) {
		return Dialog.builder()
				.type(DialogType.MULTI_ACTION)
				.typeKey(Key.minecraft("multi_action"))
				.title("Form")
				.externalTitle("Form")
				.input(DialogInput.builder().key("password").type(DialogInputType.TEXT).label("Password")
						.initial(DialogInputValue.text("")).maxLength(8).build())
				.input(DialogInput.builder().key("remember").type(DialogInputType.BOOLEAN).label("Remember")
						.initial(DialogInputValue.toggle(false))
						.onTrue("yes").onFalse("no").build())
				.input(DialogInput.builder().key("amount").type(DialogInputType.NUMBER_RANGE).label("Amount")
						.initial(DialogInputValue.number(5))
						.start(0F).end(10F).build())
				.input(DialogInput.builder().key("mode").type(DialogInputType.SINGLE_OPTION).label("Mode")
						.initial(DialogInputValue.choice("easy"))
						.option(new DialogOption("easy", "Easy", true)).option(new DialogOption("hard", "Hard", false)).build())
				.button(new DialogButton("Submit", action, false))
				.closeWithEscape(false)
				.afterAction(afterAction)
				.build();
	}

	/**
	 * Answers every command check with the result a test sets and records the checked commands.
	 */
	private static final class RecordingCommands implements Commands {
		private final List<String> checked = new ArrayList<>();
		private CommandCheck result = CommandCheck.NO_ISSUES;

		@Override
		public @NotNull Optional<CommandTree> tree() {
			return Optional.empty();
		}

		@Override
		public @NotNull CommandTree tree(@NotNull Predicate<CommandTree> matcher, @NotNull Duration timeout) {
			throw new AssertionError("Dialogs do not wait for command trees");
		}

		@Override
		public @NotNull CommandCheck check(@NotNull String command) {
			checked.add(command);
			return result;
		}
	}
}
