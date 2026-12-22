package me.whereareiam.anvil.capability.dialogs.java.nbt;

import me.whereareiam.anvil.capability.dialogs.model.action.DialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.ShowRegistryDialogAction;
import me.whereareiam.anvil.capability.dialogs.model.action.UnknownAction;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogButton;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.capability.dialogs.type.DialogType;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtList;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads a dialog from the NBT the vanilla dialog codec writes, as Minecraft 1.21.6 introduced it, into the dialogs
 * capability's {@link Dialog}, with its text flattened to plain text. The payload of each custom action stays in the
 * worker: the reader hands it to its {@link Retention} and the action carries only the handle it returns.
 *
 * <p>Missing optional fields take the vanilla defaults: a dialog closes with Escape and after an action, a notice has
 * a {@code gui.ok} button, a text input accepts 32 characters and a slider starts in the middle of its range. A
 * dialog-list dialog gets one button per listed dialog, labelled with its external title; a dialog it names from the
 * registry is labelled with its registry name, and a dialog tag lists nothing. A confirmation's buttons are
 * {@code yes} and {@code no}; every other kind, including one this Anvil version does not know, has its
 * {@code actions} followed by its {@code exit_action}. An action or after-action of an unknown type reads as
 * an {@link UnknownAction} or {@link DialogAfterAction#OTHER}, and an input of an unknown type as
 * {@link DialogInputType#OTHER}.</p>
 *
 * <pre>{@code
 * DialogReader reader = new DialogReader(actions::retainShown);
 * Dialog dialog = reader.read(packet.dialog());
 * }</pre>
 */
public final class DialogReader {
	private static final String TAG_PREFIX = "#";
	private static final String DEFAULT_BUTTON = "gui.ok";
	private static final Key ITEM = Key.minecraft("item");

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
	private static final String DESCRIPTION = "description";
	private static final String CLOSE = "close";
	private static final String NONE = "none";
	private static final String WAIT_FOR_RESPONSE = "wait_for_response";

	private final DialogActionReader actions;

	/**
	 * Creates a reader that hands the payloads of the custom actions it reads to a retention.
	 *
	 * @param retention keeps the custom actions the reader reads
	 */
	public DialogReader(@NotNull Retention retention) {
		this.actions = new DialogActionReader(this, retention);
	}

	/**
	 * Keeps the custom actions a reader reads.
	 */
	@FunctionalInterface
	public interface Retention {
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
	public @NotNull Dialog read(@NotNull NbtCompound dialog) {
		Key typeKey = DialogCodec.key(dialog, DialogCodec.TYPE);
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
				.closeWithEscape(DialogCodec.bool(dialog, CAN_CLOSE_WITH_ESCAPE, true))
				.afterAction(afterAction(DialogCodec.string(dialog, AFTER_ACTION, CLOSE)));

		for (NbtCompound body : DialogCodec.compounds(dialog.get(BODY))) builder.body(body(body));
		for (NbtCompound input : DialogCodec.compounds(dialog.get(INPUTS))) builder.input(DialogInputReader.input(input));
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
				for (NbtCompound action : DialogCodec.compounds(dialog.get(ACTIONS))) buttons.add(button(action, false));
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
				.map(actions::action)
				.orElse(null);

		return new DialogButton(ComponentText.plain(button.get(DialogCodec.LABEL)), action, exit);
	}

	private static String body(NbtCompound body) {
		if (!DialogCodec.key(body, DialogCodec.TYPE).equals(ITEM)) return ComponentText.plain(body.get(DialogCodec.CONTENTS));

		NbtTag description = body.get(DESCRIPTION);
		if (description == null) return "";

		return message(description);
	}

	/**
	 * Reads an item description, which is either a message with a width or only its text.
	 */
	private static String message(NbtTag message) {
		if (message instanceof NbtCompound compound && compound.contains(DialogCodec.CONTENTS))
			return ComponentText.plain(compound.get(DialogCodec.CONTENTS));

		return ComponentText.plain(message);
	}

	private static DialogAfterAction afterAction(String afterAction) {
		return switch (afterAction) {
			case CLOSE -> DialogAfterAction.CLOSE;
			case NONE -> DialogAfterAction.NONE;
			case WAIT_FOR_RESPONSE -> DialogAfterAction.WAIT_FOR_RESPONSE;
			default -> DialogAfterAction.OTHER;
		};
	}
}
