package me.whereareiam.anvil.integration.intellij.scenario.log;

import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * One ordered raw output entry retained for presentation by an attached session view.
 */
@Value
public class SessionLogEntry {
	@Nullable String process;
	@Nullable UUID executionId;
	long sequence;
	@NotNull String text;
	boolean error;
}
