package me.whereareiam.anvil.environment.execution.local.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.ProcessLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Retains a host workspace, executable, and endpoints across process replacements.
 */
@RequiredArgsConstructor
public final class LocalProcessTarget implements ProcessTarget {
	private final @NotNull ProcessRequest request;
	private final @NotNull Path executable;
	private final @NotNull InetSocketAddress address;
	private final @NotNull InetSocketAddress agentAddress;
	/**
	 * Host addresses of the process's listeners, which its peers on the host reach at the same address.
	 */
	private final @NotNull Map<String, InetSocketAddress> listeners;
	/**
	 * Command the Java executable is started through, such as {@code nice}; empty to start it directly.
	 */
	private final @NotNull List<String> wrapper;

	@Override
	public @NotNull ProcessExecution start(@NotNull ProcessLaunch launch) {
		if (!(launch instanceof JavaCommand command))
			throw new IllegalArgumentException("Local execution starts Java applications, not " + launch.getClass().getSimpleName());

		List<String> arguments = new ArrayList<>(wrapper);
		arguments.add(executable.toString());
		arguments.add("-Xms256m");
		arguments.add("-Xmx" + command.memoryMegabytes() + "m");

		arguments.addAll(command.jvmArguments());
		arguments.add("-jar");
		arguments.add(command.jar().toAbsolutePath().toString());
		arguments.addAll(command.arguments());

		try {
			Files.createDirectories(request.workspace());
			ProcessBuilder builder = new ProcessBuilder(arguments)
					.directory(request.workspace().toFile())
					.redirectErrorStream(true);
			builder.environment().putAll(command.environment());

			return new LocalProcess(builder.start());
		} catch (IOException failure) {
			throw new ProcessException(request.name(), "Could not launch local Java process", failure);
		}
	}

	@Override
	public @NotNull InetSocketAddress address() {
		return address;
	}

	@Override
	public @NotNull InetSocketAddress peerAddress() {
		return address;
	}

	@Override
	public @NotNull String bindAddress() {
		return address.getHostString();
	}

	@Override
	public @NotNull InetSocketAddress agentAddress() {
		return agentAddress;
	}

	@Override
	public int agentPort() {
		return agentAddress.getPort();
	}

	@Override
	public @NotNull String agentBindAddress() {
		return "127.0.0.1";
	}

	@Override
	public @NotNull Map<String, InetSocketAddress> listeners() {
		return listeners;
	}

	@Override
	public @NotNull Map<String, InetSocketAddress> peerListeners() {
		return listeners;
	}

	@Override
	public void close() {
		// Workspace retention belongs to the scenario owner.
	}
}
