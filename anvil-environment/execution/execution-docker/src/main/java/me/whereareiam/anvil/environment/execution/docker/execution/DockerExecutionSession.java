package me.whereareiam.anvil.environment.execution.docker.execution;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.network.type.NetworkExposure;
import me.whereareiam.anvil.api.network.type.NetworkServerAccess;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ContainerImage;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.docker.CleanupFailures;
import me.whereareiam.anvil.environment.execution.docker.DockerEngine;
import me.whereareiam.anvil.environment.execution.docker.DockerNetwork;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import me.whereareiam.anvil.environment.execution.docker.image.DockerImageResolver;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerPlacement;
import me.whereareiam.anvil.environment.execution.docker.model.JavaContainerEndpoints;
import me.whereareiam.anvil.environment.execution.docker.process.DockerImageTarget;
import me.whereareiam.anvil.environment.execution.docker.process.DockerProcessTarget;
import me.whereareiam.anvil.environment.execution.docker.process.DockerWorker;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Owns a private container network, every prepared target, including partial startup, and the workers that join them.
 */
final class DockerExecutionSession implements ExecutionSession {
	/** Listeners bind from here inside their container, after the game port 25565 and the agent's 25566. */
	private static final int FIRST_LISTENER_PORT = 25570;
	/** A quarter of Docker's default CPU weight of 1024, so low-priority containers yield as {@code nice} processes do. */
	private static final int LOW_PRIORITY_CPU_SHARES = 256;

	private final ExecutionContext context;
	private final DockerEngine docker;
	private final DockerNetwork dockerNetwork;
	private final DockerImageResolver images;
	private final ReservedPorts ports;

	private final List<ProcessTarget> targets = new ArrayList<>();
	private final List<DockerWorker> workers = new ArrayList<>();
	private boolean closed;

	DockerExecutionSession(ExecutionContext context, ExecutionServices services, DockerEngine docker, DockerExecutionSettings settings) {
		this.context = context;
		this.docker = docker;
		this.ports = new ReservedPorts(services.ports());
		this.images = new DockerImageResolver(services, docker.images(), settings);

		String host = System.getenv("DOCKER_HOST");
		if (host == null) host = "unix://local";
		if (!host.startsWith("unix://") && !host.startsWith("npipe://"))
			throw new ProvisioningException("Docker execution requires a local daemon with access to the scenario workspace");

		String network = "anvil-" + UUID.randomUUID();
		dockerNetwork = docker.createNetwork(network, context.networkPolicy().networkServerAccess()
				== NetworkServerAccess.PROXY_ONLY
				&& context.networkPolicy().backendNetworkExposure()
				== NetworkExposure.PRIVATE);
	}

	@Override
	public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
		if (request.image() != null) return prepareImage(request, request.image());
		if (request.javaSelection() == null)
			throw new ProvisioningException("Process '" + request.name() + "' names neither Java nor an image");
		if (request.javaSelection().source() != null)
			throw new ProvisioningException(
					"Docker execution does not support explicit host Java sources; configure a Docker image instead"
			);

		String image = images.resolve(request.javaSelection().requirement());
		String alias = alias(request);
		synchronized (this) {
			if (closed) throw new IllegalStateException("Docker environment is closed");

			DockerProcessTarget target = new DockerProcessTarget(docker.containers(), image, request, placement(alias),
					endpoints(request));
			targets.add(target);
			return target;
		}
	}

	/**
	 * Reserves the host addresses a Java process publishes: its game port and its listeners on the scenario's bind
	 * address, and its agent's port on loopback.
	 */
	private JavaContainerEndpoints endpoints(ProcessRequest request) {
		String bindAddress = context.networkPolicy().bindAddress();
		JavaContainerEndpoints.JavaContainerEndpointsBuilder endpoints = JavaContainerEndpoints.builder();
		int listenerPort = FIRST_LISTENER_PORT;
		for (String listener : request.listeners()) {
			endpoints.listener(listener, new InetSocketAddress(bindAddress, ports.reserve(bindAddress)));
			endpoints.listenerPort(listener, listenerPort++);
		}

		return endpoints
				.address(new InetSocketAddress(bindAddress, ports.reserve(bindAddress)))
				.agentAddress(new InetSocketAddress("127.0.0.1", ports.reserve("127.0.0.1")))
				.build();
	}

	private ProcessTarget prepareImage(ProcessRequest request, ContainerImage image) {
		images.ensure(image.image());
		synchronized (this) {
			if (closed) throw new IllegalStateException("Docker environment is closed");

			String bindAddress = context.networkPolicy().bindAddress();
			Map<Integer, InetSocketAddress> published = new LinkedHashMap<>();
			image.ports().forEach(port -> published.put(port, new InetSocketAddress(bindAddress, ports.reserve(bindAddress))));

			DockerImageTarget target = new DockerImageTarget(docker.containers(), request,
					Collections.unmodifiableMap(published), placement(alias(request)));
			targets.add(target);
			return target;
		}
	}

	/**
	 * Runs the JVM in a container on the scenario's network, from the oldest mapped image whose Java is recent enough.
	 */
	@Override
	public @NotNull Process launch(@NotNull JavaMainLaunch launch) {
		String image = images.resolveAtLeast(launch.javaVersion());
		synchronized (this) {
			if (closed) throw new IllegalStateException("Docker environment is closed");

			DockerWorker worker = new DockerWorker(docker.containers(), image, placement("w-" + UUID.randomUUID()), launch);
			workers.add(worker);
			return worker;
		}
	}

	private ContainerPlacement placement(String alias) {
		return ContainerPlacement.builder()
				.network(dockerNetwork.id())
				.alias(alias)
				.cpuShares(context.processPriority() == ProcessPriority.LOW ? LOW_PRIORITY_CPU_SHARES : null)
				.build();
	}

	private static String alias(ProcessRequest request) {
		return "p-" + UUID.nameUUIDFromBytes(request.name().getBytes(StandardCharsets.UTF_8));
	}

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;

		Throwable failure = null;
		for (DockerWorker worker : workers.reversed())
			failure = CleanupFailures.attempt(worker::close, failure);
		for (ProcessTarget target : targets.reversed())
			failure = CleanupFailures.attempt(target::close, failure);

		failure = CleanupFailures.attempt(dockerNetwork::close, failure);
		failure = CleanupFailures.attempt(docker::close, failure);
		failure = CleanupFailures.attempt(ports::release, failure);
		CleanupFailures.rethrow(failure);
	}
}
