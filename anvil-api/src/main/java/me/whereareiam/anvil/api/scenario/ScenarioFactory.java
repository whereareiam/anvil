package me.whereareiam.anvil.api.scenario;

import me.whereareiam.anvil.api.scenario.extension.ScenarioObserver;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Prepares a structurally validated scenario through installed scoped services.
 * The engine owns global validation, extension attachment, and the scenario setup hook.
 */
public interface ScenarioFactory {
	/**
	 * Validates domain-specific requirements and acquires the complete unstarted scenario topology.
	 * Processes that outlive the scenario may already run, or start during this call, because the scenario's
	 * own processes are prepared against them.
	 * A failing call must release resources not transferred through its return value.
	 *
	 * @param scenario structurally valid declaration
	 * @param observer optional process-generation observer retained across starts and restarts
	 * @return owned prepared context whose start operation establishes readiness before global initialization
	 */
	@NotNull ScenarioContext create(@NotNull AnvilScenario scenario, @Nullable ScenarioObserver observer);

	/**
	 * Downloads what a scenario's processes and players need without starting a process. The default prepares the
	 * scenario and finishes it at once, which obtains what its processes need; a factory whose players need files, or
	 * whose preparation starts processes, does more.
	 *
	 * @param scenario structurally valid declaration
	 */
	default void download(@NotNull AnvilScenario scenario) {
		create(scenario, null).finish(true);
	}
}
