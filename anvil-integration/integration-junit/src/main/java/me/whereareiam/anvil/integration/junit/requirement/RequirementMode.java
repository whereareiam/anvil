package me.whereareiam.anvil.integration.junit.requirement;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.scenario.exception.ScenarioRequirementsException;
import me.whereareiam.anvil.engine.config.EngineProperties;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.opentest4j.TestAbortedException;

/**
 * What a test run does with a test whose scenario the workbench refused for unmet requirements, chosen through
 * {@link EngineProperties#REQUIREMENTS_PROPERTY}.
 */
@RequiredArgsConstructor
public enum RequirementMode {
	/**
	 * Skips the test with the unmet requirements, as a test lacking accounts is skipped.
	 */
	SKIP("skip"),
	/**
	 * Fails the test, for runs that must not pass with tests left out.
	 */
	STRICT("strict");

	private final String word;

	/**
	 * Reads the mode of this test run; unset means {@link #SKIP}.
	 *
	 * @throws ExtensionConfigurationException when the property names no mode
	 */
	public static @NotNull RequirementMode fromSystemProperties() {
		String value = System.getProperty(EngineProperties.REQUIREMENTS_PROPERTY);
		if (value == null) return SKIP;

		for (RequirementMode mode : values())
			if (mode.word.equalsIgnoreCase(value.trim())) return mode;

		throw new ExtensionConfigurationException(EngineProperties.REQUIREMENTS_PROPERTY + " must be 'skip' or 'strict', not '"
				+ value + "'");
	}

	/**
	 * Returns what the test ends with when its scenario was refused.
	 *
	 * @param refused the workbench's refusal
	 * @return a skip, or the refusal itself in strict mode
	 */
	public @NotNull RuntimeException refuse(@NotNull ScenarioRequirementsException refused) {
		if (this == STRICT) return refused;

		return new TestAbortedException(refused.getMessage(), refused);
	}
}
