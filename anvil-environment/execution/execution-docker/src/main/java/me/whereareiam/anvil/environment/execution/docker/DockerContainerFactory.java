package me.whereareiam.anvil.environment.execution.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Mount;
import com.github.dockerjava.api.model.MountType;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.api.model.Volume;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.docker.attachment.ContainerAttachment;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerConfiguration;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerPlacement;
import me.whereareiam.anvil.environment.execution.docker.model.ImageContainerConfiguration;
import me.whereareiam.anvil.environment.execution.docker.model.PortBindings;
import me.whereareiam.anvil.environment.execution.docker.model.WorkerContainerConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates container handles from Anvil-owned immutable container specifications.
 */
public final class DockerContainerFactory {
	private static final int GAME_PORT = 25565;
	private static final int AGENT_PORT = 25566;

	/**
	 * Where a container user without an account in the image keeps its home, which only the container sees.
	 */
	private static final String HOME = "/tmp";

	private final DockerClient client;
	private final WorkspaceUser users;

	/**
	 * Creates containers on one engine.
	 *
	 * @param client connection to the engine
	 */
	public DockerContainerFactory(@NotNull DockerClient client) {
		this.client = client;
		this.users = new WorkspaceUser(client);
	}

	/**
	 * Creates a stopped container and returns its lifecycle handle. It runs as the owner of its workspace, so what it
	 * writes there can be read and deleted like the workspace's other files.
	 *
	 * @param configuration the container's image, command, mounts and ports
	 * @return the created container
	 */
	public @NotNull Container create(@NotNull ContainerConfiguration configuration) {
		Ports bindings = new Ports();
		List<ExposedPort> exposed = exposedPorts(published(configuration.ports()), bindings);

		CreateContainerCmd create = containerWithConsole(configuration.image(), exposed)
				.withName(configuration.name())
				.withHostConfig(javaHostConfig(configuration, bindings))
				.withAliases(configuration.alias())
				.withWorkingDir("/workspace")
				.withEntrypoint("java")
				.withCmd(configuration.command());

		Map<String, String> variables = new LinkedHashMap<>();
		String user = users.of(configuration.workspace());
		if (user != null) {
			create.withUser(user);
			variables.put("HOME", HOME);
		}
		variables.putAll(configuration.environment());

		return new Container(client, create.withEnv(environment(variables)).exec().getId());
	}

	/**
	 * Begins a container whose standard input stays open. Docker gives any other container an empty one, so its
	 * process could take no console command, its stop command included. Its label tells it apart from the containers
	 * of others.
	 */
	private CreateContainerCmd containerWithConsole(String image, List<ExposedPort> exposed) {
		return client.createContainerCmd(image)
				.withStdinOpen(true)
				.withLabels(Map.of("me.whereareiam.anvil", "true"))
				.withExposedPorts(exposed);
	}

	/**
	 * Returns the host address of each container port a Java process publishes: its game port, its agent's port and
	 * its listeners, in that order.
	 */
	private static Map<Integer, InetSocketAddress> published(PortBindings ports) {
		Map<Integer, InetSocketAddress> published = new LinkedHashMap<>();
		if (ports.game() != null) published.put(GAME_PORT, ports.game());
		if (ports.agent() != null) published.put(AGENT_PORT, ports.agent());
		published.putAll(ports.listeners());

		return published;
	}

	/**
	 * Binds each container port to its host address and returns the ports the container exposes.
	 */
	private static List<ExposedPort> exposedPorts(Map<Integer, InetSocketAddress> published, Ports bindings) {
		List<ExposedPort> exposed = new ArrayList<>();
		published.forEach((port, address) -> {
			ExposedPort exposedPort = ExposedPort.tcp(port);
			bindings.bind(exposedPort, Ports.Binding.bindIpAndPort(address.getHostString(), address.getPort()));
			exposed.add(exposedPort);
		});

		return exposed;
	}

	private static HostConfig javaHostConfig(ContainerConfiguration configuration, Ports bindings) {
		return hostConfig(configuration.network(), bindings, configuration.cpuShares())
				.withBinds(new Bind(configuration.workspace().toAbsolutePath().toString(), new Volume("/workspace")),
						new Bind(configuration.jar().toAbsolutePath().toString(), new Volume("/anvil/application.jar")));
	}

	private static HostConfig hostConfig(String network, Ports bindings, @Nullable Integer cpuShares) {
		HostConfig host = HostConfig.newHostConfig()
				.withNetworkMode(network)
				.withPortBindings(bindings)
				.withAutoRemove(false);
		if (cpuShares != null) host.withCpuShares(cpuShares);

		return host;
	}

	private static List<String> environment(Map<String, String> variables) {
		return variables.entrySet().stream()
				.map(entry -> entry.getKey() + "=" + entry.getValue())
				.toList();
	}

	/**
	 * Creates a stopped container that runs its own image, with stdin open for console commands.
	 *
	 * @param configuration the container's image, command and ports
	 * @return the created container
	 */
	public @NotNull Container createImage(@NotNull ImageContainerConfiguration configuration) {
		Ports bindings = new Ports();
		List<ExposedPort> exposed = exposedPorts(configuration.ports(), bindings);

		var create = containerWithConsole(configuration.image(), exposed)
				.withName(configuration.name())
				.withHostConfig(hostConfig(configuration.network(), bindings, configuration.cpuShares()))
				.withAliases(configuration.alias())
				.withEnv(environment(configuration.environment()));
		if (!configuration.command().isEmpty()) create.withCmd(configuration.command());

		return new Container(client, create.exec().getId());
	}

	/**
	 * Creates a stopped container that runs a JVM beside the scenario's processes, with stdin open.
	 *
	 * @param configuration the container's image, command and mounts
	 * @return the created container
	 */
	public @NotNull Container createWorker(@NotNull WorkerContainerConfiguration configuration) {
		// Unlike a bind, a mount refuses a missing source instead of creating it on the host.
		List<Mount> mounts = configuration.mounts().entrySet().stream()
				.map(mount -> new Mount()
						.withType(MountType.BIND)
						.withSource(mount.getValue().toString())
						.withTarget(mount.getKey())
						.withReadOnly(true))
				.toList();
		ContainerPlacement placement = configuration.placement();

		String id = containerWithConsole(configuration.image(), List.of())
				.withName(configuration.name())
				.withHostConfig(hostConfig(placement.network(), new Ports(), placement.cpuShares()).withMounts(mounts))
				.withAliases(placement.alias())
				.withEntrypoint("java")
				.withCmd(configuration.command())
				.exec()
				.getId();

		return new Container(client, id);
	}

	/**
	 * Attaches to a container as its console, whose output and error output are one stream, and starts it.
	 *
	 * @param container the created container
	 * @return the attachment, whose streams carry the container's console
	 * @throws ProvisioningException when Docker cannot attach to or start the container, or the wait is interrupted
	 */
	public @NotNull ContainerAttachment attachConsole(@NotNull Container container) {
		return ContainerAttachment.console(client, container);
	}

	/**
	 * Attaches to a container with its error output as a stream of its own, and starts it.
	 *
	 * @param container the created container
	 * @return the attachment, whose streams are the container's
	 * @throws ProvisioningException when Docker cannot attach to or start the container, or the wait is interrupted
	 */
	public @NotNull ContainerAttachment attachStreams(@NotNull Container container) {
		return ContainerAttachment.streams(client, container);
	}
}
