package me.whereareiam.anvil.environment.provisioning.workspace.directory;

import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.type.WorkspaceMode;
import me.whereareiam.anvil.environment.paths.PathConfinement;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceLayout;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Assigns confined scenario and process paths without creating their directories.
 */
public final class WorkspaceLayoutResolver {
	/**
	 * Assigns fresh run paths and stable persistent paths while rejecting process directory collisions.
	 * No directories are created by this operation.
	 *
	 * @param root configured workspace root
	 * @param scenario scenario and process declarations
	 * @return immutable run and process directory layout
	 */
	public @NotNull WorkspaceLayout resolve(@NotNull Path root, @NotNull AnvilScenario scenario) {
		String runId = Instant.now().toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 8);
		Path scenarioDirectory = directory(root.toAbsolutePath().normalize(), scenario.name());
		Path runDirectory = scenarioDirectory.resolve(runId);
		var layout = WorkspaceLayout.builder().runDirectory(runDirectory);

		Map<Path, String> names = new HashMap<>();
		Stream.concat(scenario.servers().stream(), scenario.proxies().stream()).forEach(process -> {
			Path parent = process.workspace().mode() == WorkspaceMode.PERSISTENT
					? scenarioDirectory.resolve("persistent") : runDirectory;
			Path directory = directory(parent, process.name());
			String previous = names.putIfAbsent(directory, process.name());
			if (previous != null)
				throw new ScenarioValidationException("Processes '" + previous + "' and '" + process.name()
						+ "' resolve to the same workspace directory: " + directory);
			layout.processDirectory(process.name(), directory);
		});
		// A container keeps no files of its own; its directory holds its console log for the run.
		scenario.containers().forEach(container -> {
			Path directory = directory(runDirectory, container.name());
			String previous = names.putIfAbsent(directory, container.name());
			if (previous != null)
				throw new ScenarioValidationException("Processes '" + previous + "' and '" + container.name()
						+ "' resolve to the same workspace directory: " + directory);
			layout.processDirectory(container.name(), directory);
		});

		return layout.build();
	}

	/**
	 * Resolves the directory a scenario or process name gets below its parent; a name that would leave or name the
	 * parent itself, such as {@code ..}, is refused.
	 */
	private @NotNull Path directory(@NotNull Path parent, @NotNull String value) {
		Path directory = parent.resolve(value.replaceAll("[^A-Za-z0-9_.-]", "-"));
		if (!PathConfinement.below(parent, directory)) throw new ScenarioValidationException("Unsafe scenario or process name: " + value);

		return directory;
	}
}
