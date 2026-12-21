package me.whereareiam.anvil.capability.dialogs.java.nbt;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogInput;
import me.whereareiam.anvil.capability.dialogs.model.dialog.DialogOption;
import me.whereareiam.anvil.capability.dialogs.model.input.DialogInputValue;
import me.whereareiam.anvil.capability.dialogs.type.DialogInputType;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtList;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtString;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads a dialog's input from the NBT the vanilla dialog codec writes. Missing optional fields take the vanilla
 * defaults: a text input accepts 32 characters and a slider starts in the middle of its range. An input of an unknown
 * type reads as {@link DialogInputType#OTHER}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DialogInputReader {
	private static final int TEXT_MAX_LENGTH = 32;
	private static final String KEY = "key";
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

	static DialogInput input(NbtCompound input) {
		DialogInput.DialogInputBuilder builder = DialogInput.builder()
				.key(DialogCodec.string(input, KEY, ""))
				.label(ComponentText.plain(input.get(DialogCodec.LABEL)));

		DialogInputType type = INPUT_TYPES.getOrDefault(DialogCodec.key(input, DialogCodec.TYPE), DialogInputType.OTHER);
		builder.type(type);
		switch (type) {
			case TEXT -> builder.initial(DialogInputValue.text(DialogCodec.string(input, DialogCodec.INITIAL, "")))
					.maxLength(DialogCodec.integer(input, MAX_LENGTH, TEXT_MAX_LENGTH));
			case BOOLEAN -> builder.initial(DialogInputValue.toggle(DialogCodec.bool(input, DialogCodec.INITIAL, false)))
					.onTrue(DialogCodec.string(input, ON_TRUE, Boolean.toString(true)))
					.onFalse(DialogCodec.string(input, ON_FALSE, Boolean.toString(false)));
			case SINGLE_OPTION -> singleOption(input, builder);
			case NUMBER_RANGE -> numberRange(input, builder);
			case OTHER -> builder.initial(null);
		}

		return builder.build();
	}

	/**
	 * Reads a choice between options, which starts at the option marked initial, else at the first.
	 */
	private static void singleOption(NbtCompound input, DialogInput.DialogInputBuilder builder) {
		List<DialogOption> options = options(input.get(OPTIONS));
		builder.options(options).initial(options.stream()
				.filter(DialogOption::initial)
				.findFirst()
				.or(() -> options.stream().findFirst())
				.map(option -> DialogInputValue.choice(option.id()))
				.orElse(null));
	}

	/**
	 * Reads a slider, which starts in the middle of its range unless the codec names where.
	 */
	private static void numberRange(NbtCompound input, DialogInput.DialogInputBuilder builder) {
		float start = DialogCodec.decimal(input, START, 0);
		float end = DialogCodec.decimal(input, END, 0);
		builder.start(start)
				.end(end)
				.step(input.number(STEP).map(step -> step.number().floatValue()).orElse(null))
				.initial(DialogInputValue.number(DialogCodec.decimal(input, DialogCodec.INITIAL, (start + end) / 2)));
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

			String id = DialogCodec.string(compound, DialogCodec.ID, "");
			String display = compound.contains(DISPLAY) ? ComponentText.plain(compound.get(DISPLAY)) : id;
			read.add(new DialogOption(id, display, DialogCodec.bool(compound, DialogCodec.INITIAL, false)));
		}

		return read;
	}
}
