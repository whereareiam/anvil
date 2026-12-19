package me.whereareiam.anvil.player.api.model.text;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * The NBT of the entities a selector finds.
 */
@Value
public class EntityNbt implements NbtSource {
	/**
	 * The entity selector, such as {@code @s}.
	 */
	@NotNull String selector;
}
