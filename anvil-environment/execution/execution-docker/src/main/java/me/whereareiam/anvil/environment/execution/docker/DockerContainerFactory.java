package me.whereareiam.anvil.environment.execution.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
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
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.time.Duration;
import java.util.ArrayList;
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

	private final @NotNull DockerClient client;

	/**
	 * Creates a stopped container and returns its lifecycle handle.
	 *
	 * @param configuration the container's image, command, mounts and ports
	 * @return the created container
	 */
	public @NotNull Container create(@NotNull ContainerConfiguration configuration) {
		ExposedPort game = ExposedPort.tcp(25565);
		ExposedPort agent = ExposedPort.tcp(25566);
		Ports bindings = new Ports();
		List<ExposedPort> exposed = new ArrayList<>();

		if (configuration.ports().game() != null) {
			bindings.bind(game, Ports.Binding.bindIpAndPort(configuration.ports().game().getHostString(),
					configuration.ports().game().getPort()));
			exposed.add(game);
		}
		if (configuration.ports().agent() != null) {
			bindings.bind(agent, Ports.Binding.bindIpAndPort(configuration.ports().agent().getHostString(),
					configuration.ports().agent().getPort()));
			exposed.add(agent);
		}

		configuration.ports().listeners().forEach((port, published) -> {
			ExposedPort listener = ExposedPort.tcp(port);
			bindings.bind(listener, Ports.Binding.bindIpAndPort(published.getHostString(), published.getPort()));
			exposed.add(listener);
		});

		HostConfig host = HostConfig.newHostConfig()
				.withNetworkMode(configuration.network())
				.withPortBindings(bindings)
				.withBinds(new Bind(configuration.workspace().toAbsolutePath().toString(), new Volume("/workspace")),
						new Bind(configuration.jar().toAbsolutePath().toString(), new Volume("/anvil/application.jar")))
				.withAutoRemove(false);
		if (configuration.cpuShares() != null) host.withCpuShares(configuration.cpuShares());

		String id = client.createContainerCmd(configuration.image())
				.withName(configuration.name())
				.withHostConfig(host)
				.withAliases(configuration.alias())
				.withExposedPorts(exposed.toArray(ExposedPort[]::new))
				.withWorkingDir("/workspace")
				.withEntrypoint("java")
				.withEnv(configuration.environment().entrySet().stream()
						.map(entry -> entry.getKey() + "=" + entry.getValue())
						.toList())
				.withCmd(configuration.command())
				.exec()
				.getId();

		return new Container(client, id);
	}

	/**
	 * Creates a stopped container that runs its own image, with stdin open for console commands.
	 *
	 * @param configuration the container's image, command and ports
	 * @return the created container
	 */
	public @NotNull Container createImage(@NotNull ImageContainerConfiguration configuration) {
		Ports bindings = new Ports();
		List<ExposedPort> exposed = new ArrayList<>();
		configuration.ports().forEach((port, published) -> {
			ExposedPort exposedPort = ExposedPort.tcp(port);
			bindings.bind(exposedPort, Ports.Binding.bindIpAndPort(published.getHostString(), published.getPort()));
			exposed.add(exposedPort);
		});

		HostConfig host = HostConfig.newHostConfig()
				.withNetworkMode(configuration.network())
				.withPortBindings(bindings)
				.withAutoRemove(false);
		if (configuration.cpuShares() != null) host.withCpuShares(configuration.cpuShares());

		var create = client.createContainerCmd(configuration.image())
				.withName(configuration.name())
				.withLabels(Map.of("me.whereareiam.anvil", "true"))
				.withHostConfig(host)
				.withAliases(configuration.alias())
				.withExposedPorts(exposed.toArray(ExposedPort[]::new))
				.withStdinOpen(true)
				.withEnv(configuration.environment().entrySet().stream()
						.map(entry -> entry.getKey() + "=" + entry.getValue())
						.toList());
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
