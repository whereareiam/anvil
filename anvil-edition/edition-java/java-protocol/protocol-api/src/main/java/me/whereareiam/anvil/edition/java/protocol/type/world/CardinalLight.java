package me.whereareiam.anvil.edition.java.protocol.type.world;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * How a client shades the faces of blocks in a dimension, as its dimension type names it.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum CardinalLight {
	/**
	 * The shading of the overworld and the end.
	 */
	DEFAULT("default"),
	/**
	 * The nether's shading, which lights every side alike.
	 */
	NETHER("nether");

	private final String serializedName;

	/**
	 * Returns the shading a dimension type's description names.
	 *
	 * @param serializedName the name, such as {@code nether}
	 * @return the shading, or {@code null} for a name Minecraft does not know
	 */
	public static @Nullable CardinalLight named(@NotNull String serializedName) {
		for (CardinalLight light : values())
			if (light.serializedName.equals(serializedName)) return light;

		return null;
	}
}
