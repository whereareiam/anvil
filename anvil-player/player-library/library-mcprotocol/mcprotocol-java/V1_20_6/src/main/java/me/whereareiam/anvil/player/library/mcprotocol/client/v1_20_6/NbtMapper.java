package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtByte;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtByteArray;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtDouble;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtFloat;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtIntArray;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtList;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtLong;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtLongArray;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtShort;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtString;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Maps between the NBT tree MCProtocolLib reads and writes, Cloudburst's {@link NbtMap} with its boxed values,
 * and the protocol's {@link NbtTag}, tag by tag: the boundary where the library's untyped values get their types, by
 * the classes Cloudburst keeps each tag type in.
 *
 * <p>A Cloudburst list holds one element type. The game writes a list of mixed types as a list of compounds, wrapping
 * each element that is not a compound, or is itself such a wrapper, in a compound with the empty key; the mapper
 * unwraps those elements when reading and wraps them again when writing such a list.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NbtMapper {
	private static final String WRAPPER_KEY = "";

	/**
	 * Maps a compound MCProtocolLib read.
	 *
	 * @param compound the library's compound
	 * @return the protocol's compound
	 */
	public static @NotNull NbtCompound compound(@NotNull NbtMap compound) {
		Map<String, NbtTag> entries = new LinkedHashMap<>();
		compound.forEach((key, value) -> entries.put(key, tag(value)));

		return new NbtCompound(entries);
	}

	/**
	 * Maps one value MCProtocolLib read.
	 *
	 * @param value the library's value: a boxed number, a string, a primitive array, a list or a compound
	 * @return the protocol's tag
	 * @throws IllegalArgumentException when the value is of no NBT type
	 */
	static @NotNull NbtTag tag(@NotNull Object value) {
		return switch (value) {
			case Byte number -> new NbtByte(number);
			case Short number -> new NbtShort(number);
			case Integer number -> new NbtInt(number);
			case Long number -> new NbtLong(number);
			case Float number -> new NbtFloat(number);
			case Double number -> new NbtDouble(number);
			case String text -> new NbtString(text);
			case byte[] values -> new NbtByteArray(values);
			case int[] values -> new NbtIntArray(values);
			case long[] values -> new NbtLongArray(values);
			case org.cloudburstmc.nbt.NbtList<?> list -> list(list);
			case NbtMap compound -> compound(compound);
			default -> throw new IllegalArgumentException("Not an NBT value: " + value.getClass().getName());
		};
	}

	/**
	 * Maps a compound for MCProtocolLib to write.
	 *
	 * @param compound the protocol's compound
	 * @return the library's compound
	 */
	public static @NotNull NbtMap map(@NotNull NbtCompound compound) {
		NbtMapBuilder map = NbtMap.builder();
		compound.entries().forEach((key, tag) -> map.put(key, value(tag)));

		return map.build();
	}

	/**
	 * Maps one tag for MCProtocolLib to write.
	 *
	 * @param tag the protocol's tag
	 * @return the library's value
	 */
	static @NotNull Object value(@NotNull NbtTag tag) {
		return switch (tag) {
			case NbtByte number -> number.value();
			case NbtShort number -> number.value();
			case NbtInt number -> number.value();
			case NbtLong number -> number.value();
			case NbtFloat number -> number.value();
			case NbtDouble number -> number.value();
			case NbtString text -> text.value();
			case NbtByteArray array -> array.values();
			case NbtIntArray array -> array.values();
			case NbtLongArray array -> array.values();
			case NbtList list -> list(list);
			case NbtCompound compound -> map(compound);
		};
	}

	private static NbtList list(org.cloudburstmc.nbt.NbtList<?> list) {
		List<NbtTag> elements = new ArrayList<>();
		for (Object element : list) elements.add(tag(unwrapped(element)));

		return new NbtList(elements);
	}

	/**
	 * Builds a list of one tag type in that type's Cloudburst list, and a list of mixed types as the game does, as a
	 * list of compounds that wraps each element which is no compound of its own.
	 */
	private static org.cloudburstmc.nbt.NbtList<?> list(NbtList list) {
		List<NbtTag> elements = list.elements();
		if (elements.isEmpty()) return org.cloudburstmc.nbt.NbtList.EMPTY;
		if (elements.stream().map(NbtTag::getClass).distinct().count() > 1)
			return new org.cloudburstmc.nbt.NbtList<>(NbtType.COMPOUND,
					elements.stream().map(NbtMapper::wrapped).toList());

		return switch (elements.getFirst()) {
			case NbtByte ignored -> typed(NbtType.BYTE, elements, (tag, out) -> {
				if (tag instanceof NbtByte number) out.accept(number.value());
			});
			case NbtShort ignored -> typed(NbtType.SHORT, elements, (tag, out) -> {
				if (tag instanceof NbtShort number) out.accept(number.value());
			});
			case NbtInt ignored -> typed(NbtType.INT, elements, (tag, out) -> {
				if (tag instanceof NbtInt number) out.accept(number.value());
			});
			case NbtLong ignored -> typed(NbtType.LONG, elements, (tag, out) -> {
				if (tag instanceof NbtLong number) out.accept(number.value());
			});
			case NbtFloat ignored -> typed(NbtType.FLOAT, elements, (tag, out) -> {
				if (tag instanceof NbtFloat number) out.accept(number.value());
			});
			case NbtDouble ignored -> typed(NbtType.DOUBLE, elements, (tag, out) -> {
				if (tag instanceof NbtDouble number) out.accept(number.value());
			});
			case NbtString ignored -> typed(NbtType.STRING, elements, (tag, out) -> {
				if (tag instanceof NbtString text) out.accept(text.value());
			});
			case NbtByteArray ignored -> typed(NbtType.BYTE_ARRAY, elements, (tag, out) -> {
				if (tag instanceof NbtByteArray array) out.accept(array.values());
			});
			case NbtIntArray ignored -> typed(NbtType.INT_ARRAY, elements, (tag, out) -> {
				if (tag instanceof NbtIntArray array) out.accept(array.values());
			});
			case NbtLongArray ignored -> typed(NbtType.LONG_ARRAY, elements, (tag, out) -> {
				if (tag instanceof NbtLongArray array) out.accept(array.values());
			});
			case NbtList ignored -> typed(NbtType.LIST, elements, (tag, out) -> {
				if (tag instanceof NbtList nested) out.accept(list(nested));
			});
			case NbtCompound ignored -> typed(NbtType.COMPOUND, elements, (tag, out) -> {
				if (tag instanceof NbtCompound compound) out.accept(map(compound));
			});
		};
	}

	private static <T> org.cloudburstmc.nbt.NbtList<T> typed(
			NbtType<T> type,
			List<NbtTag> elements,
			BiConsumer<NbtTag, Consumer<T>> value
	) {
		return new org.cloudburstmc.nbt.NbtList<>(type, elements.stream().<T>mapMulti(value).toList());
	}

	private static Object unwrapped(Object element) {
		if (element instanceof NbtMap compound && wrapper(compound)) return compound.get(WRAPPER_KEY);

		return element;
	}

	private static NbtMap wrapped(NbtTag tag) {
		if (tag instanceof NbtCompound compound && !wrapper(compound)) return map(compound);

		NbtMapBuilder wrapper = NbtMap.builder();
		wrapper.put(WRAPPER_KEY, value(tag));

		return wrapper.build();
	}

	private static boolean wrapper(NbtCompound compound) {
		return compound.entries().size() == 1 && compound.entries().containsKey(WRAPPER_KEY);
	}

	private static boolean wrapper(NbtMap compound) {
		return compound.size() == 1 && compound.containsKey(WRAPPER_KEY);
	}
}
