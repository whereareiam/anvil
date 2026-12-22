package me.whereareiam.anvil.environment.execution.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.api.model.Volume;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.docker.container.ContainerAttachment;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerConfiguration;
import me.whereareiam.anvil.environment.execution.docker.model.ImageContainerConfiguration;
import me.whereareiam.anvil.environment.execution.docker.model.PortBindings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Creates container handles from Anvil-owned immutable container specifications.
 */
@RequiredArgsConstructor
public final class DockerContainerFactory {
	private static final Duration ATTACH_TIMEOUT = Duration.ofSeconds(30);
	private static final int GAME_PORT = 25565;
	private static final int AGENT_PORT = 25566;

	private final @NotNull DockerClient client;

	/**
	 * Creates a stopped container and returns its lifecycle handle.
	 *
	 * @param configuration the container's image, command, mounts and ports
	 * @return the created container
	 */
	public @NotNull Container create(@NotNull ContainerConfiguration configuration) {
		Ports bindings = new Ports();
		List<ExposedPort> exposed = exposedPorts(published(configuration.ports()), bindings);

		String id = containerWithConsole(configuration.image(), exposed)
				.withName(configuration.name())
				.withHostConfig(javaHostConfig(configuration, bindings))
				.withAliases(configuration.alias())
				.withWorkingDir("/workspace")
				.withEntrypoint("java")
				.withEnv(environment(configuration.environment()))
				.withCmd(configuration.command())
				.exec()
				.getId();

		return new Container(client, id);
	}

	/**
	 * Begins a container whose standard input stays open. Docker gives any other container an empty one, so its
	 * process could take no console command, its stop command included.
	 */
	private CreateContainerCmd containerWithConsole(String image, List<ExposedPort> exposed) {
		return client.createContainerCmd(image)
				.withStdinOpen(true)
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
				.withLabels(Map.of("me.whereareiam.anvil", "true"))
				.withHostConfig(hostConfig(configuration.network(), bindings, configuration.cpuShares()))
				.withAliases(configuration.alias())
				.withEnv(environment(configuration.environment()));
		if (!configuration.command().isEmpty()) create.withCmd(configuration.command());

		return new Container(client, create.exec().getId());
	}

	/**
	 * Attaches process streams to a container, starts it and starts its exit watcher. When attaching fails, the
	 * attachment's streams are closed again.
	 *
	 * @param container the created container, which this starts
	 * @return the attachment, whose streams carry the container's console
	 * @throws ProvisioningException when Docker cannot attach to or start the container, or the wait is interrupted
	 */
	public @NotNull ContainerAttachment attach(@NotNull Container container) {
		PipedInputStream output = new PipedInputStream(64 * 1024);
		PipedOutputStream outputWriter = connected(output);
		PipedInputStream input = new PipedInputStream(8 * 1024);
		PipedOutputStream inputWriter = connected(input);

		ResultCallback.Adapter<Frame> callback = new ResultCallback.Adapter<>() {
			@Override
			public void onNext(Frame frame) {
				try {
					outputWriter.write(frame.getPayload());
					outputWriter.flush();
				} catch (IOException failure) {
					throw new ProvisioningException("Could not forward Docker output", failure);
				}
			}
		};

		ContainerAttachment attachment = new ContainerAttachment(output, outputWriter, input, inputWriter, callback);
		try {
			CleanupFailures.undoing(attachment::close, () -> connect(container, attachment, input, callback));
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted while attaching to a Docker container", failure);
		}

		return attachment;
	}

	private static PipedOutputStream connected(PipedInputStream reader) {
		try {
			return new PipedOutputStream(reader);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not create a Docker container stream", failure);
		}
	}

	private void connect(
			Container container,
			ContainerAttachment attachment,
			PipedInputStream input,
			ResultCallback.Adapter<Frame> callback
	) throws InterruptedException {
		// The attach is asynchronous. A container that prints its ready line at once, such as Redis, would print
		// it before the stream is connected, and the line would be lost. So the stream also replays what the
		// container printed since it started, and the container starts only once the stream is connected.
		DockerCalls.run("Could not attach Docker container " + container.id(), () -> client.attachContainerCmd(container.id())
				.withStdOut(true)
				.withStdErr(true)
				.withStdIn(input)
				.withLogs(true)
				.withFollowStream(true)
				.exec(callback));
		if (!callback.awaitStarted(ATTACH_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS))
			throw new ProvisioningException("Docker did not connect to the output of container " + container.id()
					+ " within " + ATTACH_TIMEOUT);

		container.start();
		CompletableFuture.runAsync(() -> {
			try {
				container.awaitExit();
				attachment.exited().complete(null);
			} catch (ProvisioningException failure) {
				attachment.exited().completeExceptionally(failure);
			} finally {
				attachment.close();
			}
		});
	}
}
