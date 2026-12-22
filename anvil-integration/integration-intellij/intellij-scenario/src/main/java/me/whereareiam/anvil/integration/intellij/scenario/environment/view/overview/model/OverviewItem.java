package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model;

import me.whereareiam.anvil.integration.intellij.scenario.environment.type.EnvironmentStatus;
import me.whereareiam.anvil.tooling.api.model.process.ProcessDefinition;
import me.whereareiam.anvil.tooling.api.model.process.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What a row of the overview's tree stands for.
 */
public sealed interface OverviewItem {
	/**
	 * The scenario, above its processes.
	 */
	record Scenario(
			@NotNull String name,
			@NotNull EnvironmentStatus status,
			@NotNull String description
	) implements OverviewItem {}

	/**
	 * One process, declared by the scenario, reported by its runner, or both.
	 *
	 * @param definition what the scenario declares, or null for a process only the runner knows
	 * @param live what the runner last reported, or null before the process is created
	 * @param session state of the environment the process belongs to
	 */
	record Process(
			@NotNull String name,
			@NotNull String displayName,
			@Nullable ProcessDefinition definition,
			@Nullable ProcessSnapshot live,
			@NotNull SessionState session
	) implements OverviewItem {}
}
