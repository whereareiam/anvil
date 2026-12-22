package me.whereareiam.anvil.integration.intellij.scenario.console.model;

import com.intellij.openapi.util.Key;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * A stretch of console text in one style.
 */
@Value
public class ConsoleChunk {
	@NotNull String text;

	/**
	 * The output type that names the text's style to the IDE.
	 */
	@NotNull Key<?> attributes;
}
