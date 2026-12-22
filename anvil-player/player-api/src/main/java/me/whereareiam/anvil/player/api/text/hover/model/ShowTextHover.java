package me.whereareiam.anvil.player.api.text.hover.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.text.model.Text;
import org.jetbrains.annotations.NotNull;

/**
 * Shows text, drawn on its own without the style of the text it is over.
 */
@Value
public class ShowTextHover implements TextHover {
	/**
	 * The text shown.
	 */
	@NotNull Text text;
}
