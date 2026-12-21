package me.whereareiam.anvil.capability.dialogs.java.nbt;

import me.whereareiam.anvil.capability.dialogs.model.action.ChangePageAction;
import me.whereareiam.anvil.capability.dialogs.model.action.CopyToClipboardAction;
import me.whereareiam.anvil.capability.dialogs.model.action.CustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicCustomAction;
import me.whereareiam.anvil.capability.dialogs.model.action.DynamicRunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.OpenUrlAction;
import me.whereareiam.anvil.capability.dialogs.model.action.RunCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.SuggestCommandAction;
import me.whereareiam.anvil.capability.dialogs.model.action.UnknownAction;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.capability.dialogs.type.DialogType;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtByte;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtFloat;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtList;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtString;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.util.Map.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DialogReaderTest {
	private final List<Retained> retained = new ArrayList<>();
	private final DialogReader reader = new DialogReader((id, payload) -> {
		retained.add(new Retained(id, payload));
		return retained.size();
	});

	@Test
	void readsAMultiActionFormWithEveryInputType() {
		NbtCompound form = compound(
				entry("type", text("minecraft:multi_action")),
				entry("title", compound(entry("text", text("Identica")), entry("extra", list(text(": Log in"))))),
				entry("body", compound(entry("type", text("minecraft:plain_message")), entry("contents", text("Welcome back")))),
				entry("inputs", list(
						compound(entry("type", text("minecraft:text")), entry("key", text("password")), entry("label", text("Password")),
								entry("max_length", new NbtInt(64))),
						compound(entry("type", text("boolean")), entry("key", text("remember")), entry("label", text("Remember")),
								entry("initial", NbtByte.of(true)), entry("on_true", text("yes"))),
						compound(entry("type", text("minecraft:single_option")), entry("key", text("mode")), entry("label", text("Mode")),
								entry("options", list(
										compound(entry("id", text("easy")), entry("display", text("Easy"))),
										compound(entry("id", text("hard")), entry("display", text("Hard")),
												entry("initial", NbtByte.of(true)))))),
						compound(entry("type", text("minecraft:number_range")), entry("key", text("amount")),
								entry("label", text("Amount")),
								entry("start", new NbtFloat(1)), entry("end", new NbtFloat(4)), entry("step", new NbtFloat(0.5F))),
						compound(entry("type", text("example:colour")), entry("key", text("colour"))))),
				entry("actions", list(
						compound(entry("label", text("Log in")),
								entry("action", compound(entry("type", text("minecraft:dynamic/run_command")),
								entry("template", text("login $(password)"))))),
						compound(entry("label", text("Help")), entry("action", compound(entry("type", text("minecraft:dynamic/custom")),
								entry("id", text("example:help")),
								entry("additions", compound(entry("source", text("dialog")), entry("page", new NbtInt(2))))))),
						compound(entry("label", text("Rules")), entry("action", compound(entry("type", text("minecraft:open_url")),
								entry("url", text("https://example.com/rules"))))))),
				entry("exit_action",
						compound(entry("label", text("Leave")), entry("action", compound(entry("type", text("minecraft:run_command")),
						entry("command", text("/hub")))))),
				entry("can_close_with_escape", NbtByte.of(false)),
				entry("after_action", text("wait_for_response"))
		);

		assertEquals(Dialog.builder()
				.type(DialogType.MULTI_ACTION)
				.typeKey(Key.minecraft("multi_action"))
				.title("Identica: Log in")
				.externalTitle("Identica: Log in")
				.body("Welcome back")
				.input(DialogInput.builder().key("password").type(DialogInputType.TEXT).label("Password")
						.initial(DialogInputValue.text("")).maxLength(64).build())
				.input(DialogInput.builder().key("remember").type(DialogInputType.BOOLEAN).label("Remember")
						.initial(DialogInputValue.toggle(true))
						.onTrue("yes").onFalse("false").build())
				.input(DialogInput.builder().key("mode").type(DialogInputType.SINGLE_OPTION).label("Mode")
						.initial(DialogInputValue.choice("hard"))
						.option(new DialogOption("easy", "Easy", false)).option(new DialogOption("hard", "Hard", true)).build())
				.input(DialogInput.builder().key("amount").type(DialogInputType.NUMBER_RANGE).label("Amount")
						.initial(DialogInputValue.number(2.5F))
						.start(1F).end(4F).step(0.5F).build())
				.input(DialogInput.builder().key("colour").type(DialogInputType.OTHER).label("").build())
				.button(new DialogButton("Log in", new DynamicRunCommandAction("login $(password)"), false))
				.button(new DialogButton("Help", new DynamicCustomAction(Key.of("example", "help"), 1), false))
				.button(new DialogButton("Rules", new OpenUrlAction("https://example.com/rules"), false))
				.button(new DialogButton("Leave", new RunCommandAction("/hub"), true))
				.closeWithEscape(false)
				.afterAction(DialogAfterAction.WAIT_FOR_RESPONSE)
				.build(), reader.read(form));
		assertEquals(List.of(new Retained(Key.of("example", "help"),
				compound(entry("source", text("dialog")), entry("page", new NbtInt(2))))),
				retained);
	}

	@Test
	void readsTheDefaultsOfNoticesAndTheButtonsOfConfirmations() {
		NbtCompound notice = compound(
				entry("type", text("minecraft:notice")),
				entry("title", compound(entry("translate", text("menu.paused")))),
				entry("body", list(
						compound(entry("type", text("minecraft:plain_message")), entry("contents", text("First"))),
						compound(entry("type", text("minecraft:item")), entry("item", compound(entry("id", text("minecraft:diamond")))),
								entry("description", compound(entry("contents", text("Shiny")))))))
		);
		NbtCompound confirmation = compound(
				entry("type", text("minecraft:confirmation")),
				entry("title", text("Leave?")),
				entry("yes",
						compound(entry("label", text("Yes")),
						entry("action", compound(entry("type", text("minecraft:custom")), entry("id", text("example:leave")))))),
				entry("no", compound(entry("label", text("No"))))
		);

		Dialog shownNotice = reader.read(notice);
		Dialog shownConfirmation = reader.read(confirmation);

		assertEquals("menu.paused", shownNotice.title());
		assertEquals(List.of("First", "Shiny"), shownNotice.body());
		assertEquals(List.of(new DialogButton("gui.ok", null, true)), shownNotice.buttons());
		assertTrue(shownNotice.closeWithEscape());
		assertEquals(DialogAfterAction.CLOSE, shownNotice.afterAction());
		assertEquals(List.of(
				new DialogButton("Yes", new CustomAction(Key.of("example", "leave"), 1), false),
				new DialogButton("No", null, true)
		), shownConfirmation.buttons());
	}

	@Test
	void readsNestedDialogsAndTheEntriesOfADialogList() {
		NbtCompound rules = compound(entry("type", text("minecraft:notice")), entry("title", text("Rules")),
				entry("external_title", text("Server rules")));
		NbtCompound menu = compound(
				entry("type", text("minecraft:dialog_list")),
				entry("title", text("Menu")),
				entry("dialogs", list(rules)),
				entry("exit_action",
						compound(entry("label", text("Back")), entry("action", compound(entry("type", text("minecraft:show_dialog")),
						entry("dialog", text("example:main"))))))
		);
		NbtCompound tagged = compound(entry("type", text("minecraft:dialog_list")), entry("title", text("Extras")),
				entry("dialogs", text("#minecraft:pause_screen_additions")));
		NbtCompound named = compound(entry("type", text("minecraft:dialog_list")), entry("title", text("Named")),
				entry("dialogs", list(text("example:rules"))));
		NbtCompound opening = compound(entry("type", text("minecraft:notice")), entry("title", text("Open")),
				entry("action",
						compound(entry("label", text("Rules")),
						entry("action", compound(entry("type", text("minecraft:show_dialog")), entry("dialog", rules))))));

		Dialog list = reader.read(menu);

		Dialog nested = assertInstanceOf(ShowDialogAction.class, list.buttons().getFirst().action()).dialog();
		assertEquals("Server rules", list.buttons().getFirst().label());
		assertEquals("Rules", nested.title());
		assertEquals(new DialogButton("Back", new ShowRegistryDialogAction(Key.of("example", "main"), null), true), list.buttons().get(1));
		assertEquals(List.of(), reader.read(tagged).buttons());
		assertEquals(List.of(new DialogButton("example:rules", new ShowRegistryDialogAction(Key.of("example", "rules"), null), false)),
				reader.read(named).buttons());
		assertEquals(new ShowDialogAction(reader.read(rules)), reader.read(opening).buttons().getFirst().action());
	}

	@Test
	void readsEveryActionTypeWithTheValueItCarriesAndKeepsCustomPayloadsInTheWorker() {
		NbtCompound actions = compound(
				entry("type", text("minecraft:multi_action")),
				entry("title", text("Actions")),
				entry("actions", list(
						button("Suggest", compound(entry("type", text("suggest_command")), entry("command", text("/msg")))),
						button("Copy", compound(entry("type", text("minecraft:copy_to_clipboard")), entry("value", text("code")))),
						button("Page", compound(entry("type", text("minecraft:change_page")), entry("page", new NbtInt(3)))),
						button("Ping", compound(entry("type", text("minecraft:custom")), entry("id", text("example:ping")),
								entry("payload", compound(entry("ping", NbtByte.of(true)))))),
						button("Wave", compound(entry("type", text("example:wave"))))))
		);

		assertEquals(List.of(
				new SuggestCommandAction("/msg"),
				new CopyToClipboardAction("code"),
				new ChangePageAction(3),
				new CustomAction(Key.of("example", "ping"), 1),
				new UnknownAction(Key.of("example", "wave"))
		), reader.read(actions).buttons().stream().map(DialogButton::action).toList());
		assertEquals(List.of(new Retained(Key.of("example", "ping"), compound(entry("ping", NbtByte.of(true))))), retained);
	}

	@Test
	void readsUnknownKindsAndAfterActionsWithoutFailing() {
		NbtCompound unknown = compound(
				entry("type", text("example:wizard")),
				entry("title", text("Wizard")),
				entry("actions",
						list(button("Next", compound(entry("type", text("minecraft:run_command")), entry("command", text("next")))))),
				entry("after_action", text("example:linger"))
		);

		Dialog dialog = reader.read(unknown);

		assertEquals(DialogType.OTHER, dialog.type());
		assertEquals(Key.of("example", "wizard"), dialog.typeKey());
		assertEquals(List.of(new DialogButton("Next", new RunCommandAction("next"), false)),
				dialog.buttons());
		assertEquals(DialogAfterAction.OTHER, dialog.afterAction());
	}

	@Test
	void startsASliderInTheMiddleOfItsRange() {
		NbtCompound slider = compound(
				entry("type", text("minecraft:notice")),
				entry("title", text("Volume")),
				entry("inputs", compound(entry("type", text("minecraft:number_range")), entry("key", text("volume")),
						entry("start", new NbtInt(0)), entry("end", new NbtInt(10))))
		);

		DialogInput volume = reader.read(slider).inputs().getFirst();

		assertEquals(DialogInputValue.number(5), volume.initial());
		assertEquals(0F, volume.start());
		assertEquals(10F, volume.end());
		assertNull(volume.step());
	}

	private static NbtCompound button(String label, NbtCompound action) {
		return compound(entry("label", text(label)), entry("action", action));
	}

	@SafeVarargs
	private static NbtCompound compound(Map.Entry<String, ? extends NbtTag>... entries) {
		Map<String, NbtTag> map = new LinkedHashMap<>();
		for (Map.Entry<String, ? extends NbtTag> entry : entries) map.put(entry.getKey(), entry.getValue());

		return new NbtCompound(map);
	}

	private static NbtList list(NbtTag... elements) {
		return new NbtList(List.of(elements));
	}

	private static NbtString text(String value) {
		return new NbtString(value);
	}

	/**
	 * A custom action the reader handed to its retention.
	 */
	private record Retained(Key id, NbtTag payload) {
	}
}
