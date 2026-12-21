package me.whereareiam.anvil.environment.execution.docker.model;

import lombok.Builder;
import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Where a process's containers run: the scenario's network, the alias other containers reach them by, and their CPU
 * weight. Every generation of the process is placed the same way.
 */
@Value
@Builder
public class ContainerPlacement {
	/**
	 * The identifier of the scenario's container network.
	 */
	@NotNull String network;

	/**
	 * The name other containers on the network reach the process's containers by.
	 */
	@NotNull String alias;

	/**
	 * The containers' CPU weight, or null for Docker's default.
	 */
	@Nullable Integer cpuShares;
}
