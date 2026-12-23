package me.whereareiam.anvil.testkit.tests.server.fixture;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.exception.ScenarioRequirementsException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.integration.junit.requirement.RequirementMode;
import org.jetbrains.annotations.NotNull;

/**
 * Starts the scenarios of tests that run an engine of their own, by the rule {@code @AnvilTest} follows.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LiveScenarios {
	/**
	 * Starts a scenario, or skips the test with the reasons when the chosen workbench cannot run it.
	 *
	 * @param engine the test's engine
	 * @param scenario the scenario to start
	 * @return the ready scenario
	 */
	public static @NotNull ScenarioContext start(@NotNull ScenarioEngine engine, @NotNull AnvilScenario scenario) {
		try {
			return engine.start(scenario);
		} catch (ScenarioRequirementsException refused) {
			throw RequirementMode.fromSystemProperties().refuse(refused);
		}
	}
}
