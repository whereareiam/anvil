package me.whereareiam.anvil.integration.intellij.scenario.tooling;

import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLogEntry;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import org.jetbrains.annotations.NotNull;

/**
 * Receives runner snapshots, output, and the first failure. Callbacks may run on any thread.
 */
public interface LaunchListener {
	default void snapshot(@NotNull SessionSnapshot snapshot) {}

	default void output(@NotNull SessionLogEntry entry) {}

	/**
	 * Reports the first failure as soon as it occurs, before cleanup completes {@link ToolingLaunch#outcome()}.
	 */
	default void failed(@NotNull Throwable failure) {}
}
