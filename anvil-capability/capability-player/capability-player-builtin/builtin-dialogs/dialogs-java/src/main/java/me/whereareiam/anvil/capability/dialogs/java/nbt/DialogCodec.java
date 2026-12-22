package me.whereareiam.anvil.capability.dialogs.java.nbt;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtList;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtNumber;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The shape of the vanilla dialog codec's NBT that the dialog readers share: the names of its fields, and how a field
 * of each type reads, with the value a missing field takes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DialogCodec {
	static final String TYPE = "type";
	static final String LABEL = "label";
	static final String CONTENTS = "contents";
	static final String ID = "id";
	static final String INITIAL = "initial";

	/**
	 * Reads a list or a single compound as a list of compounds, as the vanilla codec writes a one-element list.
	 */
	static List<NbtCompound> compounds(@Nullable NbtTag value) {
		if (value instanceof NbtCompound compound) return List.of(compound);
		if (value instanceof NbtList list) return list.elements(NbtCompound.class);

		return List.of();
	}

	static String string(NbtCompound compound, String key, String fallback) {
		return compound.string(key).map(NbtString::value).orElse(fallback);
	}

	static boolean bool(NbtCompound compound, String key, boolean fallback) {
		return compound.number(key).map(NbtNumber::asBoolean).orElse(fallback);
	}

	static int integer(NbtCompound compound, String key, int fallback) {
		return compound.number(key).map(value -> value.number().intValue()).orElse(fallback);
	}

	static float decimal(NbtCompound compound, String key, float fallback) {
		return compound.number(key).map(value -> value.number().floatValue()).orElse(fallback);
	}

	/**
	 * Reads a key, which the codec writes without its namespace when it is {@code minecraft}.
	 */
	static Key key(NbtCompound compound, String field) {
		return Key.parse(string(compound, field, ""));
	}
}
