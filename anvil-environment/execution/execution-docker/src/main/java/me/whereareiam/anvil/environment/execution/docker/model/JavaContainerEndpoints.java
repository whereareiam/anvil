package me.whereareiam.anvil.environment.execution.docker.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.Map;

/**
 * The host addresses a Java process's containers publish, which stay the same across its generations: its game
 * address, its agent's address and its listeners, with the port each listener binds inside the container.
 */
@Value
@Builder
public class JavaContainerEndpoints {
	/**
	 * The host address of the process's game listener.
	 */
	@NotNull InetSocketAddress address;

	/**
	 * The loopback host address of the process's agent.
	 */
	@NotNull InetSocketAddress agentAddress;

	/**
	 * Host addresses of the process's listeners, by listener name.
	 */
	@NotNull
	@Singular
	Map<String, InetSocketAddress> listeners;

	/**
	 * The port each listener binds inside the container, by listener name.
	 */
	@NotNull
	@Singular
	Map<String, Integer> listenerPorts;
}
