package me.whereareiam.anvil.player.api.text.content.nbt.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * The NBT of a command storage.
 */
@Value
public class StorageNbt implements NbtSource {
	/**
	 * The storage's key, such as {@code arbor:state}.
	 */
	@NotNull Key storage;
}
