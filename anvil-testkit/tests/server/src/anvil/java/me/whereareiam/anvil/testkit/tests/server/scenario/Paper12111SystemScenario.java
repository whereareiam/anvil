package me.whereareiam.anvil.testkit.tests.server.scenario;

import me.whereareiam.anvil.api.scenario.AnvilScenarioDefinition;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import org.jetbrains.annotations.NotNull;

/**
 * Direct Paper 1.21.11 release of the live matrix, which behaviour tests and the IDE start on its own.
 */
public final class Paper12111SystemScenario implements AnvilScenarioDefinition {
	@Override
	public @NotNull AnvilScenario define() {
		return CompatibilityScenarioFactory.releaseScenario(MinecraftVersion.parse("1.21.11"));
	}
}
