package me.whereareiam.anvil.environment.execution.docker.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Immutable Docker container specification assembled by a process target.
 */
@Value
@Builder
public class ContainerConfiguration {
	@NotNull String name;
	@NotNull String network;
	@NotNull String alias;
	@NotNull String image;

	@NotNull Path workspace;
	@NotNull Path jar;

	@NotNull PortBindings ports;

	@Singular("argument")
	@NotNull List<String> command;

	@Singular("environment")
	@NotNull Map<String, String> environment;

	/**
	 * The container's CPU weight against the others, or null for Docker's default; a low weight lets it yield to
	 * other work on the machine.
	 */
	@Nullable Integer cpuShares;
}
