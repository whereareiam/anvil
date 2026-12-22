package me.whereareiam.anvil.capability.dialogs.java;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.capability.dialogs.model.click.DialogValue;
import me.whereareiam.anvil.capability.dialogs.model.input.ChoiceValue;
import me.whereareiam.anvil.capability.dialogs.model.input.NumberValue;
import me.whereareiam.anvil.capability.dialogs.model.input.TextValue;
import me.whereareiam.anvil.capability.dialogs.model.input.ToggleValue;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtByte;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtFloat;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Builds the payload of a custom click as the client does: the compound the action declared, or an empty one when it
 * declared none, with the value of each input put in under the input's key, replacing a declared entry with the same
 * key, as the tag its kind writes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClickPayload {
	/**
	 * Builds a click's payload.
	 *
	 * @param declared the payload or additions the action declared, or {@code null} for none
	 * @param values the input values in input order, empty for a static custom click
	 * @return the payload: a text or option as a string tag, a checkbox as a byte tag of {@code 1} or {@code 0} and a
	 * slider as a float tag
	 * @throws IllegalArgumentException when the declared payload is not a compound
	 */
	static @NotNull NbtCompound of(@Nullable NbtTag declared, @NotNull List<DialogValue> values) {
		NbtCompound payload = declared == null ? NbtCompound.EMPTY : compound(declared);
		for (DialogValue value : values) payload = payload.with(value.key(), tag(value));

		return payload;
	}

	private static NbtCompound compound(NbtTag declared) {
		if (declared instanceof NbtCompound compound) return compound;

		throw new IllegalArgumentException("The custom click's payload " + declared + " is not a compound");
	}

	private static NbtTag tag(DialogValue value) {
		return switch (value.value()) {
			case TextValue text -> new NbtString(text.text());
			case ChoiceValue choice -> new NbtString(choice.option());
			case ToggleValue toggle -> NbtByte.of(toggle.checked());
			case NumberValue number -> new NbtFloat(number.number());
		};
	}
}
