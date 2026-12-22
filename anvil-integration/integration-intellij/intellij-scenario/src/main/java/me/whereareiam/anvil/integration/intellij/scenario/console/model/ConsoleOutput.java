package me.whereareiam.anvil.integration.intellij.scenario.console.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.scenario.console.ConsoleLevel;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One decoded output entry, ready to print.
 */
@Value
@Builder
public class ConsoleOutput {
	@Singular
	@NotNull List<ConsoleChunk> chunks;
	@NotNull ConsoleLevel level;
}
