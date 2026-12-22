package me.whereareiam.anvil.capability.dialogs.java.nbt;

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
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the action a dialog's button runs from the NBT the vanilla dialog codec writes. The payload of each custom
 * action stays in the worker: the reader hands it to its {@link DialogReader.Retention} and the action carries only
 * the handle it returns. A show-dialog action's own dialog is read by the {@link DialogReader} the action belongs to,
 * and an action of an unknown type reads as an {@link UnknownAction}.
 */
@RequiredArgsConstructor
final class DialogActionReader {
	private static final String COMMAND = "command";
	private static final String URL = "url";
	private static final String VALUE = "value";
	private static final String PAGE = "page";
	private static final String DIALOG = "dialog";
	private static final String PAYLOAD = "payload";
	private static final String TEMPLATE = "template";
	private static final String ADDITIONS = "additions";

	private final @NotNull DialogReader dialogs;
	private final @NotNull DialogReader.Retention retention;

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

	DialogAction action(NbtCompound action) {
		Key key = DialogCodec.key(action, DialogCodec.TYPE);
		ActionType type = ActionType.of(key);
		if (type == null) return new UnknownAction(key);

		return switch (type) {
			case RUN_COMMAND -> new RunCommandAction(DialogCodec.string(action, COMMAND, ""));
			case SUGGEST_COMMAND -> new SuggestCommandAction(DialogCodec.string(action, COMMAND, ""));
			case OPEN_URL -> new OpenUrlAction(DialogCodec.string(action, URL, ""));
			case COPY_TO_CLIPBOARD -> new CopyToClipboardAction(DialogCodec.string(action, VALUE, ""));
			case CHANGE_PAGE -> new ChangePageAction(DialogCodec.integer(action, PAGE, 0));
			case SHOW_DIALOG -> show(key, action.get(DIALOG));
			case CUSTOM -> {
				Key id = DialogCodec.key(action, DialogCodec.ID);
				yield new CustomAction(id, retention.retain(id, action.get(PAYLOAD)));
			}
			case DYNAMIC_RUN_COMMAND -> new DynamicRunCommandAction(DialogCodec.string(action, TEMPLATE, ""));
			case DYNAMIC_CUSTOM -> {
				Key id = DialogCodec.key(action, DialogCodec.ID);
				yield new DynamicCustomAction(id, retention.retain(id, action.get(ADDITIONS)));
			}
		};
	}

	/**
	 * Reads the dialog a show-dialog action opens: the dialog itself, or its registry name. An action naming neither
	 * cannot be pressed and reads as unknown.
	 */
	private DialogAction show(Key type, @Nullable NbtTag dialog) {
		if (dialog instanceof NbtCompound inline) return new ShowDialogAction(dialogs.read(inline));
		if (dialog instanceof NbtString name) return new ShowRegistryDialogAction(Key.parse(name.value()), null);

		return new UnknownAction(type);
	}
}
