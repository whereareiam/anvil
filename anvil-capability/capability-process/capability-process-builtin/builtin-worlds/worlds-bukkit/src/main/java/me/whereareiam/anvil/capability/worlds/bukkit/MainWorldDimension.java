package me.whereareiam.anvil.capability.worlds.bukkit;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The dimensions of a server's main world, which Bukkit keeps as worlds named after the main world with a suffix of
 * each dimension, and their vanilla keys.
 */
@RequiredArgsConstructor
enum MainWorldDimension {
	OVERWORLD("", "minecraft:overworld"),
	NETHER("_nether", "minecraft:the_nether"),
	END("_the_end", "minecraft:the_end");

	private final String suffix;
	private final String key;

	/**
	 * Returns the vanilla key of a world that is a dimension of the main world.
	 *
	 * @param main the main world's name
	 * @param name the world's name
	 * @return the dimension's key, or {@code null} when the world is none of the main world's dimensions
	 */
	static @Nullable String key(@NotNull String main, @NotNull String name) {
		for (MainWorldDimension dimension : values())
			if (name.equals(main + dimension.suffix)) return dimension.key;

		return null;
	}
}
