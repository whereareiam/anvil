package me.whereareiam.anvil.integration.intellij.scenario.runconfiguration.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Sources an editor can offer, the one a configuration has saved, and a hint for the user.
 */
@Value
@Builder
public class SourceChoice {
	@Singular("source")
	@NotNull List<ScenarioSource> available;

	/**
	 * The saved source, or null when it is unavailable or none is saved.
	 */
	@Nullable ScenarioSource selected;
	@NotNull String hint;
}
