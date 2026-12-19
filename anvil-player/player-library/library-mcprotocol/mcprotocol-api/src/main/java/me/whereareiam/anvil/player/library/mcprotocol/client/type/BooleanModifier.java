package me.whereareiam.anvil.player.library.mcprotocol.client.type;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The operation of a boolean environment attribute's modifier, which a dimension type's attributes may name from
 * Minecraft 1.21.11 on instead of a value: the game's {@code BooleanModifier}, which combines the attribute's value with
 * the modifier's argument.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum BooleanModifier {
	/**
	 * Replaces the value with the argument.
	 */
	OVERRIDE("override"),
	/**
	 * Both the value and the argument.
	 */
	AND("and"),
	/**
	 * Not both the value and the argument.
	 */
	NAND("nand"),
	/**
	 * Either the value or the argument.
	 */
	OR("or"),
	/**
	 * Neither the value nor the argument.
	 */
	NOR("nor"),
	/**
	 * Exactly one of the value and the argument.
	 */
	XOR("xor"),
	/**
	 * Both or neither of the value and the argument.
	 */
	XNOR("xnor");

	private final String serializedName;

	/**
	 * Returns the modifier a dimension type's description names.
	 *
	 * @param serializedName the name, such as {@code xor}
	 * @return the modifier, or {@code null} for a name no boolean attribute has
	 */
	public static @Nullable BooleanModifier named(@NotNull String serializedName) {
		for (BooleanModifier modifier : values())
			if (modifier.serializedName.equals(serializedName)) return modifier;

		return null;
	}

	/**
	 * Combines an attribute's value with the modifier's argument.
	 *
	 * @param value the attribute's value
	 * @param argument the modifier's argument
	 * @return the modified value
	 */
	public boolean apply(boolean value, boolean argument) {
		return switch (this) {
			case OVERRIDE -> argument;
			case AND -> value && argument;
			case NAND -> !(value && argument);
			case OR -> value || argument;
			case NOR -> !(value || argument);
			case XOR -> value ^ argument;
			case XNOR -> value == argument;
		};
	}
}
