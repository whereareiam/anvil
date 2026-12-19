package me.whereareiam.anvil.capability.dialogs.java;

import lombok.RequiredArgsConstructor;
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
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.capability.dialogs.type.DialogType;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtList;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtNumber;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtString;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads a dialog from the NBT the vanilla dialog codec writes, as Minecraft 1.21.6 introduced it, into the dialogs
 * capability's {@link Dialog}, with its text flattened by {@link ComponentText}. The payload of each custom action
 * stays in the worker: the reader hands it to its {@link Retention} and the action carries only the handle it
 * returns.
 *
 * <p>Missing optional fields take the vanilla defaults: a dialog closes with Escape and after an action, a notice has
 * a {@code gui.ok} button, a text input accepts 32 characters and a slider starts in the middle of its range. A
 * dialog-list dialog gets one button per listed dialog, labelled with its external title; a dialog it names from the
 * registry is labelled with its registry name, and a dialog tag lists nothing. A confirmation's buttons are
 * {@code yes} and {@code no}; every other kind, including one this Anvil version does not know, has its
 * {@code actions} followed by its {@code exit_action}. An action or after-action of an unknown type reads as
 * an {@link UnknownAction} or {@link DialogAfterAction#OTHER}, and an input of an unknown type as
 * {@link DialogInputType#OTHER}.</p>
 */
@RequiredArgsConstructor
final class DialogReader {
	private static final String TAG_PREFIX = "#";
	private static final String DEFAULT_BUTTON = "gui.ok";
	private static final int TEXT_MAX_LENGTH = 32;

	// Fields of the dialog codec.
	private static final String TYPE = "type";
	private static final String TITLE = "title";
	private static final String EXTERNAL_TITLE = "external_title";
	private static final String BODY = "body";
	private static final String INPUTS = "inputs";
	private static final String CAN_CLOSE_WITH_ESCAPE = "can_close_with_escape";
	private static final String AFTER_ACTION = "after_action";
	private static final String ACTION = "action";
	private static final String ACTIONS = "actions";
	private static final String EXIT_ACTION = "exit_action";
	private static final String YES = "yes";
	private static final String NO = "no";
	private static final String DIALOGS = "dialogs";
	private static final String LABEL = "label";
	private static final String CONTENTS = "contents";
	private static final String DESCRIPTION = "description";

	// Body types.
	private static final Key ITEM = Key.minecraft("item");

	// Action fields.
	private static final String COMMAND = "command";
	private static final String URL = "url";
	private static final String VALUE = "value";
	private static final String PAGE = "page";
	private static final String DIALOG = "dialog";
	private static final String ID = "id";
	private static final String PAYLOAD = "payload";
	private static final String TEMPLATE = "template";
	private static final String ADDITIONS = "additions";

	// After-actions.
	private static final String CLOSE = "close";
	private static final String NONE = "none";
	private static final String WAIT_FOR_RESPONSE = "wait_for_response";

	// Input fields.
	private static final String KEY = "key";
	private static final String INITIAL = "initial";
	private static final String MAX_LENGTH = "max_length";
	private static final String ON_TRUE = "on_true";
	private static final String ON_FALSE = "on_false";
	private static final String OPTIONS = "options";
	private static final String DISPLAY = "display";
	private static final String START = "start";
	private static final String END = "end";
	private static final String STEP = "step";

	private static final Map<Key, DialogInputType> INPUT_TYPES = Map.of(
			Key.minecraft("text"), DialogInputType.TEXT,
			Key.minecraft("boolean"), DialogInputType.BOOLEAN,
			Key.minecraft("single_option"), DialogInputType.SINGLE_OPTION,
			Key.minecraft("number_range"), DialogInputType.NUMBER_RANGE
	);

	private final @NotNull Retention retention;

	/**
	 * The types of the actions Minecraft's dialogs run, by the key the codec names each by.
	 */
	private enum ActionType {
		RUN_COMMAND("run_command"),
		SUGGEST_COMMAND("suggest_command"),
		OPEN_URL("open_url"),
		COPY_TO_CLIPBOARD("copy_to_clipboard"),
		CHANGE_PAGE("change_page"),
		SHOW_DIALOG("show_dialog"),
		CUSTOM("custom"),
		DYNAMIC_RUN_COMMAND("dynamic/run_command"),
		DYNAMIC_CUSTOM("dynamic/custom");

		private static final Map<Key, ActionType> BY_KEY = Arrays.stream(values())
				.collect(Collectors.toUnmodifiableMap(type -> type.key, Function.identity()));

		private final Key key;

		ActionType(String path) {
			this.key = Key.minecraft(path);
		}

		static @Nullable ActionType of(Key key) {
			return BY_KEY.get(key);
		}
	}

	/**
	 * Keeps the custom actions a reader reads.
	 */
	@FunctionalInterface
	interface Retention {
		/**
		 * Keeps a custom action.
		 *
		 * @param id the custom click's ID
		 * @param payload the payload or additions the action declared, or {@code null} for none
		 * @return the handle the capability's action carries
		 */
		long retain(@NotNull Key id, @Nullable NbtTag payload);
	}

	/**
	 * Reads a dialog.
	 *
	 * @param dialog the dialog's NBT
	 * @return the capability's dialog
	 */
	@NotNull Dialog read(@NotNull NbtCompound dialog) {
		Key typeKey = key(dialog, TYPE);
		DialogType type = DialogType.of(typeKey);
		String title = ComponentText.plain(dialog.get(TITLE));
		String externalTitle = dialog.contains(EXTERNAL_TITLE)
				? ComponentText.plain(dialog.get(EXTERNAL_TITLE))
				: title;
		Dialog.DialogBuilder builder = Dialog.builder()
				.type(type)
				.typeKey(typeKey)
				.title(title)
				.externalTitle(externalTitle)
				.closeWithEscape(bool(dialog, CAN_CLOSE_WITH_ESCAPE, true))
				.afterAction(afterAction(string(dialog, AFTER_ACTION, CLOSE)));

		for (NbtCompound body : compounds(dialog.get(BODY))) builder.body(body(body));
		for (NbtCompound input : compounds(dialog.get(INPUTS))) builder.input(input(input));
		buttons(type, dialog).forEach(builder::button);

		return builder.build();
	}

	private List<DialogButton> buttons(DialogType type, NbtCompound dialog) {
		List<DialogButton> buttons = new ArrayList<>();
		switch (type) {
			case NOTICE -> buttons.add(dialog.compound(ACTION)
					.map(action -> button(action, true))
					.orElseGet(() -> new DialogButton(DEFAULT_BUTTON, null, true)));
			case CONFIRMATION -> {
				dialog.compound(YES).ifPresent(yes -> buttons.add(button(yes, false)));
				dialog.compound(NO).ifPresent(no -> buttons.add(button(no, true)));
			}
			case DIALOG_LIST -> {
				buttons.addAll(listed(dialog.get(DIALOGS)));
				dialog.compound(EXIT_ACTION).ifPresent(exit -> buttons.add(button(exit, true)));
			}
			case MULTI_ACTION, SERVER_LINKS, OTHER -> {
				for (NbtCompound action : compounds(dialog.get(ACTIONS))) buttons.add(button(action, false));
				dialog.compound(EXIT_ACTION).ifPresent(exit -> buttons.add(button(exit, true)));
			}
		}

		return buttons;
	}

	/**
	 * Reads the dialogs of a dialog list, which is one dialog or tag, or a list of dialogs, each a registry name or
	 * the dialog itself.
	 */
	private List<DialogButton> listed(@Nullable NbtTag dialogs) {
		List<DialogButton> buttons = new ArrayList<>();
		if (dialogs instanceof NbtString name && name.value().startsWith(TAG_PREFIX)) return buttons;

		for (NbtTag entry : entries(dialogs)) {
			if (entry instanceof NbtString name) {
				Key registryName = Key.parse(name.value());
				buttons.add(new DialogButton(registryName.toString(), new ShowRegistryDialogAction(registryName, null),
						false));
				continue;
			}
			if (!(entry instanceof NbtCompound inline)) continue;

			Dialog listed = read(inline);
			buttons.add(new DialogButton(listed.externalTitle(), new ShowDialogAction(listed), false));
		}

		return buttons;
	}

	private static List<NbtTag> entries(@Nullable NbtTag dialogs) {
		if (dialogs == null) return List.of();
		if (dialogs instanceof NbtList list) return list.elements();

		return List.of(dialogs);
	}

	private DialogButton button(NbtCompound button, boolean exit) {
		DialogAction action = button.compound(ACTION)
				.map(this::action)
				.orElse(null);

		return new DialogButton(ComponentText.plain(button.get(LABEL)), action, exit);
	}

	private DialogAction action(NbtCompound action) {
		Key key = key(action, TYPE);
		ActionType type = ActionType.of(key);
		if (type == null) return new UnknownAction(key);

		return switch (type) {
			case RUN_COMMAND -> new RunCommandAction(string(action, COMMAND, ""));
			case SUGGEST_COMMAND -> new SuggestCommandAction(string(action, COMMAND, ""));
			case OPEN_URL -> new OpenUrlAction(string(action, URL, ""));
			case COPY_TO_CLIPBOARD -> new CopyToClipboardAction(string(action, VALUE, ""));
			case CHANGE_PAGE -> new ChangePageAction(integer(action, PAGE, 0));
			case SHOW_DIALOG -> show(key, action.get(DIALOG));
			case CUSTOM -> {
				Key id = key(action, ID);
				yield new CustomAction(id, retention.retain(id, action.get(PAYLOAD)));
			}
			case DYNAMIC_RUN_COMMAND -> new DynamicRunCommandAction(string(action, TEMPLATE, ""));
			case DYNAMIC_CUSTOM -> {
				Key id = key(action, ID);
				yield new DynamicCustomAction(id, retention.retain(id, action.get(ADDITIONS)));
			}
		};
	}

	/**
	 * Reads the dialog a show-dialog action opens: the dialog itself, or its registry name. An action naming neither
	 * cannot be pressed and reads as unknown.
	 */
	private DialogAction show(Key type, @Nullable NbtTag dialog) {
		if (dialog instanceof NbtCompound inline) return new ShowDialogAction(read(inline));
		if (dialog instanceof NbtString name) return new ShowRegistryDialogAction(Key.parse(name.value()), null);

		return new UnknownAction(type);
	}

	private static String body(NbtCompound body) {
		if (!key(body, TYPE).equals(ITEM)) return ComponentText.plain(body.get(CONTENTS));

		NbtTag description = body.get(DESCRIPTION);
		if (description == null) return "";

		return message(description);
	}

	/**
	 * Reads an item description, which is either a message with a width or only its text.
	 */
	private static String message(NbtTag message) {
		if (message instanceof NbtCompound compound && compound.contains(CONTENTS)) return ComponentText.plain(compound.get(CONTENTS));

		return ComponentText.plain(message);
	}

	private static DialogInput input(NbtCompound input) {
		DialogInput.DialogInputBuilder builder = DialogInput.builder()
				.key(string(input, KEY, ""))
				.label(ComponentText.plain(input.get(LABEL)));

		DialogInputType type = INPUT_TYPES.getOrDefault(key(input, TYPE), DialogInputType.OTHER);
		builder.type(type);
		switch (type) {
			case TEXT -> builder.initial(DialogInputValue.text(string(input, INITIAL, "")))
					.maxLength(integer(input, MAX_LENGTH, TEXT_MAX_LENGTH));
			case BOOLEAN -> builder.initial(DialogInputValue.toggle(bool(input, INITIAL, false)))
					.onTrue(string(input, ON_TRUE, Boolean.toString(true)))
					.onFalse(string(input, ON_FALSE, Boolean.toString(false)));
			case SINGLE_OPTION -> {
				List<DialogOption> options = options(input.get(OPTIONS));
				builder.options(options).initial(options.stream()
						.filter(DialogOption::initial)
						.findFirst()
						.or(() -> options.stream().findFirst())
						.map(option -> DialogInputValue.choice(option.id()))
						.orElse(null));
			}
			case NUMBER_RANGE -> {
				float start = decimal(input, START, 0);
				float end = decimal(input, END, 0);
				builder.start(start)
						.end(end)
						.step(input.number(STEP).map(step -> step.number().floatValue()).orElse(null))
						.initial(DialogInputValue.number(decimal(input, INITIAL, (start + end) / 2)));
			}
			case OTHER -> builder.initial(null);
		}

		return builder.build();
	}

	private static List<DialogOption> options(@Nullable NbtTag options) {
		List<DialogOption> read = new ArrayList<>();
		if (!(options instanceof NbtList list)) return read;

		for (NbtTag option : list.elements()) {
			if (option instanceof NbtString id) {
				read.add(new DialogOption(id.value(), id.value(), false));
				continue;
			}
			if (!(option instanceof NbtCompound compound)) continue;

			String id = string(compound, ID, "");
			String display = compound.contains(DISPLAY) ? ComponentText.plain(compound.get(DISPLAY)) : id;
			read.add(new DialogOption(id, display, bool(compound, INITIAL, false)));
		}

		return read;
	}

	private static DialogAfterAction afterAction(String afterAction) {
		return switch (afterAction) {
			case CLOSE -> DialogAfterAction.CLOSE;
			case NONE -> DialogAfterAction.NONE;
			case WAIT_FOR_RESPONSE -> DialogAfterAction.WAIT_FOR_RESPONSE;
			default -> DialogAfterAction.OTHER;
		};
	}

	/**
	 * Reads a list or a single compound as a list of compounds, as the vanilla codec writes a one-element list.
	 */
	private static List<NbtCompound> compounds(@Nullable NbtTag value) {
		if (value instanceof NbtCompound compound) return List.of(compound);
		if (value instanceof NbtList list) return list.elements(NbtCompound.class);

		return List.of();
	}

	private static String string(NbtCompound compound, String key, String fallback) {
		return compound.string(key).map(NbtString::value).orElse(fallback);
	}

	private static boolean bool(NbtCompound compound, String key, boolean fallback) {
		return compound.number(key).map(NbtNumber::asBoolean).orElse(fallback);
	}

	private static int integer(NbtCompound compound, String key, int fallback) {
		return compound.number(key).map(value -> value.number().intValue()).orElse(fallback);
	}

	private static float decimal(NbtCompound compound, String key, float fallback) {
		return compound.number(key).map(value -> value.number().floatValue()).orElse(fallback);
	}

	/**
	 * Reads a key, which the codec writes without its namespace when it is {@code minecraft}.
	 */
	private static Key key(NbtCompound compound, String field) {
		return Key.parse(string(compound, field, ""));
	}
}
