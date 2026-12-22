package me.whereareiam.anvil.player.api.text.content.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.text.content.nbt.model.NbtSource;
import me.whereareiam.anvil.player.api.text.model.Text;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Values read from NBT, which the server normally resolves before it sends the text.
 */
@Value
public class NbtContent implements TextContent {
	/**
	 * The NBT path read, such as {@code Items[0].id}.
	 */
	@NotNull String path;
	/**
	 * Whether the values read are text components themselves.
	 */
	boolean interpret;
	/**
	 * The text between two values, or {@code null} for the game's default, from Minecraft 1.17.
	 */
	@Nullable Text separator;
	/**
	 * What holds the NBT: a block, the entities a selector finds, or a command storage.
	 */
	@NotNull NbtSource source;
}
