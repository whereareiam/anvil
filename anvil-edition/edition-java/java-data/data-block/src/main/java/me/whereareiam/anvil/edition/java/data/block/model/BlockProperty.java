package me.whereareiam.anvil.edition.java.data.block.model;

import lombok.Value;
import me.whereareiam.anvil.edition.java.data.block.type.BlockPropertyType;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One state property of a block, such as a stair's {@code facing}, and the values it takes.
 *
 * <p>Values are in vanilla's order, which numbers the block's states: boolean properties are {@code true, false},
 * integer properties count up from their lowest value, and the last property of a block varies fastest between
 * consecutive state IDs. The property's {@link #type() type} reads a value: {@link #flag(String)} a boolean's and
 * {@link #number(String)} an integer's.</p>
 */
@Value
public class BlockProperty {
	/**
	 * The property's name, such as {@code waterlogged}.
	 */
	@NotNull String name;
	/**
	 * What kind of values the property takes.
	 */
	@NotNull BlockPropertyType type;
	/**
	 * The values the property takes, as vanilla writes them in a block state string.
	 */
	@NotNull List<String> values;

	/**
	 * Creates a state property.
	 *
	 * @param name   the property's name, such as {@code waterlogged}
	 * @param type   what kind of values the property takes
	 * @param values the values the property takes, in vanilla's order; the property keeps a copy
	 */
	public BlockProperty(@NotNull String name, @NotNull BlockPropertyType type, @NotNull List<String> values) {
		this.name = name;
		this.type = type;
		this.values = List.copyOf(values);
	}

	/**
	 * Reads one of a boolean property's values.
	 *
	 * @param value one of the property's values
	 * @return whether the value is {@code true}, the first of a boolean property's values
	 * @throws IllegalStateException when the property is not boolean
	 * @throws IllegalArgumentException when the value is not one of the property's
	 */
	public boolean flag(@NotNull String value) {
		return indexOf(value, BlockPropertyType.BOOL) == 0;
	}

	/**
	 * Reads one of an integer property's values.
	 *
	 * @param value one of the property's values
	 * @return the number
	 * @throws IllegalStateException when the property is not an integer property
	 * @throws IllegalArgumentException when the value is not one of the property's
	 */
	public int number(@NotNull String value) {
		indexOf(value, BlockPropertyType.INT);

		return Integer.parseInt(value);
	}

	private int indexOf(String value, BlockPropertyType expected) {
		if (type != expected) throw new IllegalStateException("Property " + name + " is " + type + ", not " + expected);

		int index = values.indexOf(value);
		if (index < 0) throw new IllegalArgumentException("Property " + name + " has no value " + value);

		return index;
	}
}
