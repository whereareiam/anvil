package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model;

import me.whereareiam.anvil.integration.intellij.scenario.environment.type.EnvironmentStatus;
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation.ScenarioProcess;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;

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
	 * One process of the scenario.
	 *
	 * @param process what the scenario declares and its runner reports of the process
	 * @param session state of the environment the process belongs to
	 */
	record Process(@NotNull ScenarioProcess process, @NotNull SessionState session) implements OverviewItem {}
}
