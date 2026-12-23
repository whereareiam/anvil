package me.whereareiam.anvil.player.connection;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.connection.RemoteAddressResolver.Resolution;
import me.whereareiam.anvil.player.model.PlayerEnvironment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;

/**
 * Resolves where a scenario's player connects: a process of the scenario at its listener's address, from the
 * player's declared source address when the process would see it, or a remote where the vanilla client would.
 */
@RequiredArgsConstructor
public final class GameConnectionResolver {
	/**
	 * Resolves a remote's address as the vanilla client does.
	 */
	private final @NotNull RemoteAddressResolver remoteAddresses;
	private final @NotNull ScenarioProcesses processes;
	/**
	 * Where the scenario's workers run and reach its processes.
	 */
	private final @NotNull PlayerEnvironment environment;

	/**
	 * Returns the connection to a running process of the scenario.
	 *
	 * @param options the player's options
	 * @param name name of the process the player joins
	 * @return the process's address, also as a worker reaches it, the declared virtual host and the source address,
	 * if one is declared
	 * @throws ScenarioValidationException when the declared source address would not reach the process as itself
	 */
	public @NotNull GameConnection process(@NotNull PlayerOptions options, @NotNull String name) {
		RunningProcess target = processes.get(name);

		return GameConnection.builder()
				.address(target.address())
				.workerAddress(environment.workerAddresses().apply(name))
				.virtualHost(options.connection().virtualHost())
				.sourceAddress(sourceAddress(options, target))
				.build();
	}

	/**
	 * Connects where the vanilla client would and announces the host it would, unless the player's connection
	 * declares a virtual host. A remote's listener is not on this machine's loopback interface, so a source address
	 * could not reach it.
	 *
	 * @param options the player's options
	 * @param remote the remote the player joins
	 * @return the resolved address and the announced host
	 * @throws ScenarioValidationException when the player declares a source address or the remote cannot be reached
	 * from where the player runs
	 */
	public @NotNull GameConnection remote(@NotNull PlayerOptions options, @NotNull RemoteEndpoint remote) {
		String declared = options.connection().sourceAddress();
		if (declared != null)
			throw new ScenarioValidationException("Player '" + options.name() + "' declares the source address "
					+ declared + ", but its target '" + remote.name() + "' is a remote that Anvil does not run; a "
					+ "loopback source address only reaches a process of the scenario. Declare no source address");

		Resolution resolution = remoteAddresses.resolve(remote);
		InetAddress resolved = resolution.address().getAddress();
		if (!environment.machineLoopbackShared() && resolved != null && resolved.isLoopbackAddress())
			throw new ScenarioValidationException("Player '" + options.name() + "' cannot join the remote '" + remote.name()
					+ "' at " + resolution.address() + ": the scenario's players run inside its execution environment, "
					+ "such as a container network, where loopback is not that machine's. Declare the remote at an address "
					+ "other machines reach, or use local execution");

		String virtualHost = options.connection().virtualHost();

		return GameConnection.builder()
				.address(resolution.address())
				.virtualHost(virtualHost == null ? resolution.announcedHost() : virtualHost)
				.build();
	}

	/**
	 * Resolves the source address only when the joined process will see it: the scenario's execution must hand
	 * connections over unchanged, the target must listen on loopback in the same address family, and this machine
	 * must be able to bind the address. Any other case is refused rather than connecting from another address.
	 */
	private @Nullable InetAddress sourceAddress(PlayerOptions options, RunningProcess target) {
		String declared = options.connection().sourceAddress();
		if (declared == null) return null;

		String player = "Player '" + options.name() + "' declares the source address " + declared;
		if (!environment.sourceAddressesPreserved())
			throw new ScenarioValidationException(player + ", but the scenario's execution provider translates game "
					+ "connections, so process '" + target.name() + "' would see another address; Docker execution, for "
					+ "example, forwards published ports through its own network. Use local execution or declare no source address");

		InetAddress address = parseLiteral(declared);
		InetAddress listener = target.address().getAddress();
		if (listener == null || !listener.isLoopbackAddress() || listener.getClass() != address.getClass())
			throw new ScenarioValidationException(player + ", but process '" + target.name() + "' listens on "
					+ target.address() + "; a loopback source address only reaches a loopback listener of the same address family");

		try (Socket socket = new Socket()) {
			socket.bind(new InetSocketAddress(address, 0));
		} catch (IOException unavailable) {
			throw new ScenarioValidationException(player + ", which this machine cannot bind (" + unavailable.getMessage()
					+ "). Linux routes all of 127.0.0.0/8 to loopback; macOS configures only 127.0.0.1 unless an alias "
					+ "is added, for example with 'sudo ifconfig lo0 alias " + declared + "'", unavailable);
		}

		return address;
	}

	private static InetAddress parseLiteral(String literal) {
		try {
			// The connection accepted only an address literal, so this never looks a name up.
			return InetAddress.getByName(literal);
		} catch (UnknownHostException invalid) {
			throw new IllegalStateException("Validated source address '" + literal + "' is not an address literal", invalid);
		}
	}
}
