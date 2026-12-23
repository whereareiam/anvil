package me.whereareiam.anvil.workbench.remote;

import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.provisioning.artifact.api.ArtifactResolver;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaProvisioner;
import me.whereareiam.anvil.environment.provisioning.workspace.api.WorkspaceProvisioner;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.JavaMainLaunch;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.launch.model.Launch;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Greeting;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.protocol.workbench.model.OfferedExecution;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReadFacts;
import me.whereareiam.anvil.workbench.remote.execution.RemoteExecutionProvider;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.remote.port.ExposedPorts;
import me.whereareiam.anvil.workbench.remote.provisioning.RemoteArtifacts;
import me.whereareiam.anvil.workbench.remote.provisioning.RemoteJava;
import me.whereareiam.anvil.workbench.remote.provisioning.RemoteWorkspaces;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A workbench on another machine, paired with this engine: the engine plans and orchestrates here, and everything
 * the workbench holds and runs stays there. Addresses of its processes are mirrored on this machine's loopback,
 * files of this machine reach it through {@link #store(Path)}, and services on this machine's loopback reach its
 * processes through {@link #expose(int)}.
 */
public final class RemoteWorkbench implements Workbench {
	private final @NotNull WorkbenchConnection connection;
	private final @NotNull String name;
	private final @NotNull Greeting greeting;
	private final @NotNull Map<String, BoundExecutionProvider> executions;
	private final @NotNull Uploads uploads;
	private final @NotNull ExposedPorts exposedPorts;

	private RemoteWorkbench(
			@NotNull Pairing pairing,
			@NotNull DownloadPolicy downloads,
			@NotNull InetAddress mirrorAddress
	) {
		this.connection = WorkbenchConnection.open(pairing, this::carryBack);
		this.exposedPorts = new ExposedPorts(connection);
		greeting = CleanupFailures.undoing(connection::close,
				() -> connection.call(new Hello(WireProtocol.VERSION, downloads)));
		name = pairing.name();

		executions = CleanupFailures.undoing(connection::close, () -> offered(mirrorAddress));
		uploads = new Uploads(connection);
	}

	/**
	 * Makes a provider of each execution the workbench offers.
	 */
	private Map<String, BoundExecutionProvider> offered(InetAddress mirrorAddress) {
		Map<String, BoundExecutionProvider> providers = new LinkedHashMap<>();
		for (OfferedExecution offered : greeting.executions())
			providers.put(offered.id(), new RemoteExecutionProvider(connection, offered,
					() -> facts().unavailableExecutions().get(offered.id()), mirrorAddress));

		return Map.copyOf(providers);
	}

	/**
	 * Connects to a paired workbench and checks that it speaks this engine's protocol.
	 *
	 * @param pairing the engine's pairing
	 * @param downloads what the workbench may download for the engine while they are connected
	 * @return the connected workbench
	 * @throws WorkbenchException when it cannot be reached, refuses the engine or speaks another protocol, or when its
	 *         operator forbids downloads the policy asks for
	 */
	public static @NotNull RemoteWorkbench connect(@NotNull Pairing pairing, @NotNull DownloadPolicy downloads) {
		return new RemoteWorkbench(pairing, downloads, InetAddress.getLoopbackAddress());
	}

	/**
	 * Connects to a paired workbench whose processes' ports are mirrored at another loopback address, which an
	 * engine and a workbench on the same machine need, as both would otherwise take the same port.
	 *
	 * @param pairing the engine's pairing
	 * @param downloads what the workbench may download for the engine while they are connected
	 * @param mirrorAddress loopback address to mirror ports at, such as {@code 127.0.0.2}
	 * @return the connected workbench
	 * @throws WorkbenchException when it cannot be reached, refuses the engine or speaks another protocol, or when its
	 *         operator forbids downloads the policy asks for
	 */
	public static @NotNull RemoteWorkbench connect(
			@NotNull Pairing pairing,
			@NotNull DownloadPolicy downloads,
			@NotNull InetAddress mirrorAddress
	) {
		return new RemoteWorkbench(pairing, downloads, mirrorAddress);
	}

	@Override
	public @NotNull String name() {
		return name;
	}

	@Override
	public @NotNull WorkbenchFacts facts() {
		return connection.call(new ReadFacts()).facts();
	}

	@Override
	public @NotNull Map<String, BoundExecutionProvider> executions() {
		return executions;
	}

	@Override
	public @NotNull Path workDirectory() {
		return greeting.workDirectory();
	}

	@Override
	public @NotNull Path cacheDirectory() {
		return greeting.cacheDirectory();
	}

	@Override
	public @NotNull Path store(@NotNull Path file) {
		return uploads.store(file);
	}

	@Override
	public void expose(int port) throws IOException {
		exposedPorts.expose(port);
	}

	@Override
	public @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		return new RemoteProcess(connection, connection.request(new Launch(launch)).handle());
	}

	@Override
	public @NotNull ArtifactResolver artifacts() {
		return new RemoteArtifacts(connection);
	}

	@Override
	public @NotNull JavaProvisioner java() {
		return new RemoteJava(connection);
	}

	@Override
	public @NotNull WorkspaceProvisioner workspaces() {
		return new RemoteWorkspaces(connection);
	}

	/**
	 * Carries a connection a workbench process made to an exposed port back to the service on this machine.
	 */
	private void carryBack(ReverseConnection reverse) {
		exposedPorts.carryBack(reverse);
	}

	@Override
	public void close() {
		try {
			connection.close();
		} catch (IOException ignored) {
			// The workbench releases everything the engine held when the connection ends.
		}
	}
}
