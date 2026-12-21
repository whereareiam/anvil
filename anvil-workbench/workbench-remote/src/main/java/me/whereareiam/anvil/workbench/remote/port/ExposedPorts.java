package me.whereareiam.anvil.workbench.remote.port;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.workbench.protocol.model.connection.Reverse;
import me.whereareiam.anvil.workbench.protocol.model.message.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.model.workbench.Expose;
import me.whereareiam.anvil.workbench.remote.CleanupFailures;
import me.whereareiam.anvil.workbench.remote.WorkbenchConnection;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Makes ports on the engine's loopback reachable from the workbench's processes: the workbench listens on the same
 * port of its loopback, and each connection a process makes to it is carried back to the service on this machine
 * through a reverse stream of its own.
 */
@RequiredArgsConstructor
public final class ExposedPorts {
	/**
	 * Connection to the workbench.
	 */
	private final @NotNull WorkbenchConnection connection;
	private final Set<Integer> exposed = ConcurrentHashMap.newKeySet();

	/**
	 * Exposes a port of the engine's loopback to the workbench, once.
	 *
	 * @param port port a service on this machine listens on
	 * @throws IOException when the workbench cannot listen on it
	 */
	public void expose(int port) throws IOException {
		if (!exposed.add(port)) return;
		CleanupFailures.undoing(() -> exposed.remove(port), () -> connection.request(new Expose(port)));
	}

	/**
	 * Carries a connection a workbench process made to an exposed port back to the service on this machine.
	 *
	 * @param reverse the connection the workbench announced
	 */
	public void carryBack(@NotNull ReverseConnection reverse) {
		Thread.ofVirtual().name("anvil-reverse").start(() -> {
			try {
				Socket local = new Socket();
				local.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), reverse.port()), 5000);
				Socket remote = connection.stream(token -> new Reverse(token, reverse.id()));
				relay(local, remote);
				relay(remote, local);
			} catch (IOException unreachable) {
				// The service on this machine is gone; the workbench's connection ends with the stream.
			}
		});
	}

	private static void relay(Socket from, Socket to) {
		Thread.ofVirtual().name("anvil-reverse-relay").start(() -> {
			try (to) {
				from.getInputStream().transferTo(to.getOutputStream());
			} catch (IOException ignored) {
				// Either end went away.
			}
		});
	}
}
