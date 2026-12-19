package me.whereareiam.anvil.capability.world.model.level;

import lombok.Value;
import me.whereareiam.anvil.capability.world.type.LevelGeneration;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * What the client was told about the level it is in when it joined or respawned in it.
 */
@Value
public class Level {
	/**
	 * The key of the level, such as {@code minecraft:the_nether}: the dimension the player is in.
	 */
	@NotNull Key dimension;
	/**
	 * The level's dimension type.
	 */
	@NotNull DimensionType type;
	/**
	 * How the server generates the level.
	 */
	@NotNull LevelGeneration generation;
}
