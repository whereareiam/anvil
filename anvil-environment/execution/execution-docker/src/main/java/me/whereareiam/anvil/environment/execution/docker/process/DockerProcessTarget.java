package me.whereareiam.anvil.environment.execution.docker.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.ProcessLaunch;
import me.whereareiam.anvil.environment.execution.api.model.process.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.docker.DockerContainerFactory;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerConfiguration;
import me.whereareiam.anvil.environment.execution.docker.model.PortBindings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Owns successive containers sharing the same workspace and network endpoints.
 */
@RequiredArgsConstructor
public final class DockerProcessTarget implements ProcessTarget {
	private final @NotNull DockerContainerFactory docker;

	private final @NotNull String network;
	private final @NotNull String alias;
	private final @NotNull String image;
	private final @NotNull ProcessRequest request;
	private final @NotNull InetSocketAddress address;
	private final @NotNull InetSocketAddress agentAddress;
	/**
	 * Host addresses of the process's listeners, by listener name.
	 */
	private final @NotNull Map<String, InetSocketAddress> listeners;
	/**
	 * The port each listener binds inside the container, by listener name.
	 */
	private final @NotNull Map<String, Integer> listenerPorts;
	/**
	 * The containers' CPU weight, or null for Docker's default.
	 */
	private final @Nullable Integer cpuShares;

	private @Nullable Container container;

	@Override
	public synchronized @NotNull ProcessExecution start(@NotNull ProcessLaunch launch) {
		if (!(launch instanceof JavaCommand command))
			throw new IllegalArgumentException("Process '" + request.name() + "' starts a Java application, not an image");
		close();

		PortBindings.PortBindingsBuilder ports = PortBindings.builder()
				.game(request.publishGame() ? address : null)
				.agent(request.agent() ? agentAddress : null);
		listenerPorts.forEach((listener, port) -> ports.listener(port, listeners.get(listener)));


		Container created = docker.create(ContainerConfiguration.builder()
				.name("anvil-process-" + UUID.randomUUID())
				.network(network)
				.alias(alias)
				.image(image)
				.workspace(request.workspace())
				.jar(command.jar())
				.ports(ports.build())
				.command(javaArguments(command))
				.environment(command.environment())
				.cpuShares(cpuShares)
				.build());

		container = created;

		return new DockerProcess(docker, created);
	}

	private List<String> javaArguments(JavaCommand command) {
		List<String> arguments = new ArrayList<>();
		arguments.add("-Xms256m");
		arguments.add("-Xmx" + command.memoryMegabytes() + "m");

		arguments.addAll(command.jvmArguments());
		arguments.add("-jar");
		arguments.add("/anvil/application.jar");
		arguments.addAll(command.arguments());

		return arguments;
	}

	@Override
	public @NotNull InetSocketAddress address() {
		return address;
	}

	@Override
	public @NotNull InetSocketAddress peerAddress() {
		return InetSocketAddress.createUnresolved(alias, 25565);
	}

	@Override
	public @NotNull String bindAddress() {
		return "0.0.0.0";
	}

	@Override
	public @NotNull InetSocketAddress agentAddress() {
		return agentAddress;
	}

	@Override
	public int agentPort() {
		return 25566;
	}

	@Override
	public @NotNull String agentBindAddress() {
		return "0.0.0.0";
	}

	@Override
	public @NotNull Map<String, InetSocketAddress> listeners() {
		return listeners;
	}

	@Override
	public @NotNull Map<String, InetSocketAddress> peerListeners() {
		Map<String, InetSocketAddress> peers = new LinkedHashMap<>();
		listenerPorts.forEach((listener, port) -> peers.put(listener, InetSocketAddress.createUnresolved(alias, port)));

		return peers;
	}

	@Override
	public synchronized void close() {
		if (container == null) return;
		container.remove();
		container = null;
	}
}
