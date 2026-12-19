package me.whereareiam.anvil.player.api.model.text.content;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * A sprite drawn inside the text, from Minecraft 1.21.9.
 */
@Value
public class SpriteContent implements TextContent {
	/**
	 * The atlas the sprite is in, such as {@code minecraft:blocks}.
	 */
	@NotNull Key atlas;
	/**
	 * The sprite, such as {@code minecraft:block/stone}.
	 */
	@NotNull Key sprite;
}
