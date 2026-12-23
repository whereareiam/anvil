package me.whereareiam.anvil.environment.execution.local;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.network.type.NetworkExposure;
import me.whereareiam.anvil.api.network.type.NetworkServerAccess;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.local.config.LocalExecutionSettings;
import me.whereareiam.anvil.environment.execution.local.process.JavaMainLauncher;
import me.whereareiam.anvil.environment.execution.local.process.LocalProcessTarget;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Selects host Java and allocates process-local endpoints for one scenario.
 */
@RequiredArgsConstructor
final class LocalExecutionSession implements ExecutionSession {
	/** Starts a process with a lower scheduling priority that its threads and child processes inherit. */
	private static final List<String> LOW_PRIORITY = List.of("nice", "-n", "10");

	private final @NotNull ExecutionContext context;
	private final @NotNull ExecutionServices services;
	private final @NotNull LocalExecutionSettings settings;
	private final @NotNull LocalRuntimePreparation runtime;
	private final Set<Integer> ports = new HashSet<>();
	private final List<Process> launched = new ArrayList<>();
	private boolean closed;

	@Override
	public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
		if (request.image() != null)
			throw new ProvisioningException("Local execution runs no container images; run container '" + request.name()
					+ "' with an execution provider that does, such as executionProviderId(\"docker\")");
		if (context.networkPolicy().networkServerAccess() == NetworkServerAccess.PROXY_ONLY
				&& context.networkPolicy().backendNetworkExposure() == NetworkExposure.PRIVATE)
			throw new ProvisioningException("Local execution cannot enforce proxy-only private backend access");

		JavaSelection java = Objects.requireNonNull(request.javaSelection(), "A Java process needs a Java selection");
		JavaSource source = java.source() == null ? settings.source(java.requirement()) : java.source();

		Path executable = runtime.executable(request, source);
		String bindAddress = context.networkPolicy().bindAddress();
		Map<String, InetSocketAddress> listeners = new LinkedHashMap<>();
		request.listeners().forEach(listener -> listeners.put(listener, new InetSocketAddress(bindAddress, port(bindAddress))));

		return new LocalProcessTarget(request, executable,
				new InetSocketAddress(bindAddress, port(bindAddress)),
				new InetSocketAddress("127.0.0.1", port("127.0.0.1")),
				Map.copyOf(listeners),
				context.processPriority() == ProcessPriority.LOW ? LOW_PRIORITY : List.of());
	}

	private synchronized int port(String address) {
		int port = services.ports().reserve(address);
		ports.add(port);

		return port;
	}

	/**
	 * Runs the JVM on the host with the Java that runs Anvil, where it reaches every process at its host address.
	 */
	@Override
	public synchronized @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		if (closed) throw new IllegalStateException("The local execution session is closed");

		Process process = new JavaMainLauncher(services.workDirectory()).start(launch);
		launched.add(process);

		return process;
	}

	/**
	 * Ends the JVMs that still run and releases the ports of this scenario's processes, whose generations their
	 * scenario has stopped.
	 */
	@Override
	public synchronized void close() {
		closed = true;
		launched.forEach(Process::destroyForcibly);
		launched.clear();
		ports.forEach(services.ports()::release);
		ports.clear();
	}
}
