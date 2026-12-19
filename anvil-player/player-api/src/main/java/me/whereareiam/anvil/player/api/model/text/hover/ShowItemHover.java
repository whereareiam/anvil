package me.whereareiam.anvil.player.api.model.text.hover;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * Shows an item's tooltip.
 */
@Value
public class ShowItemHover implements TextHover {
	/**
	 * The item's key, such as {@code minecraft:diamond_sword}.
	 */
	@NotNull Key item;
	/**
	 * The number of items.
	 */
	int count;
}
