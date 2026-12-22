package me.whereareiam.anvil.player.api.text.content.nbt.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * The NBT of the block entity at a position.
 */
@Value
public class BlockNbt implements NbtSource {
	/**
	 * The block's coordinates as the server wrote them, which may be relative, such as {@code ~ ~1 ~}.
	 */
	@NotNull String coordinates;
}
