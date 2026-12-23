package me.whereareiam.anvil.workbench.remote.port;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.workbench.protocol.connection.model.Reverse;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Expose;
import me.whereareiam.anvil.workbench.remote.CleanupFailures;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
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
				Socket remote = connection.stream((token, session) -> new Reverse(token, session, reverse.id()));
				Socket local = CleanupFailures.undoing(remote::close, () -> connect(reverse.port()));
				relay(local, remote);
				relay(remote, local);
			} catch (IOException unreachable) {
				// The service on this machine is gone; closing the stream ended the process's connection.
			}
		});
	}

	private static Socket connect(int port) throws IOException {
		Socket local = new Socket();
		return CleanupFailures.undoing(local::close, () -> {
			local.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000);

			return local;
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
