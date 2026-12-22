package me.whereareiam.anvil.edition.java.protocol.nbt.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * A string tag.
 */
@Value
public class NbtString implements NbtTag {
	/**
	 * The tag's text.
	 */
	@NotNull String value;
}
