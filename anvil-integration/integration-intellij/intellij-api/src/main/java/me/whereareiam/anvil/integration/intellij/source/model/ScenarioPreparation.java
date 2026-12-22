package me.whereareiam.anvil.integration.intellij.source.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Executable instructions that prepare a scenario source's caller-owned tooling manifest.
 */
@Value
@Builder
public class ScenarioPreparation {
	@Singular("argument")
	@NotNull List<String> command;
	@NotNull Path workingDirectory;
	@NotNull Path manifestPath;
	/**
	 * Variables added to the inherited environment, such as the build tool's Java home.
	 */
	@Singular("variable")
	@NotNull Map<String, String> environment;
}
