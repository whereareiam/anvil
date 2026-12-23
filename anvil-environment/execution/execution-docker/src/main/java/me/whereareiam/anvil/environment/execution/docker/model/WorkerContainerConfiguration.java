package me.whereareiam.anvil.environment.execution.docker.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Immutable specification of a container that runs a JVM beside the scenario's processes and publishes no port.
 */
@Value
@Builder
public class WorkerContainerConfiguration {
	@NotNull String name;
	@NotNull ContainerPlacement placement;
	@NotNull String image;

	/**
	 * Existing files and directories of the host the container reads but cannot change, by their path inside it.
	 */
	@NotNull
	@Singular
	Map<String, Path> mounts;

	/**
	 * Arguments to the {@code java} executable.
	 */
	@NotNull
	@Singular("argument")
	List<String> command;
}
