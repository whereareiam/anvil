package me.whereareiam.anvil.player.api.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetAddress;
import java.net.InetSocketAddress;

/**
 * Resolved connection of one player to the game listener of a server or proxy: where the client connects, the host
 * its handshake announces and the local address it connects from. A protocol library must honour the virtual host
 * and the source address, or refuse the player when it is created; it never ignores either one.
 *
 * <pre>{@code
 * GameConnection connection = GameConnection.builder()
 *         .address(new InetSocketAddress("127.0.0.1", 25577))
 *         .virtualHost("games.example.test")
 *         .sourceAddress(InetAddress.getByName("127.0.0.2"))
 *         .build();
 * }</pre>
 */
@Value
@Builder
public class GameConnection {
	/**
	 * Game listener of the selected server or proxy, which a client in the engine's own JVM connects to.
	 */
	@NotNull InetSocketAddress address;

	/**
	 * Where a worker started through {@link ProtocolWorkerLauncher} reaches that listener, or null when that is the
	 * {@link #address() address} too. Processes in containers, for example, are reached there by their name and port
	 * inside the scenario's network, which mean nothing outside it.
	 */
	@Nullable InetSocketAddress workerAddress;

	/**
	 * Host the client writes into its handshake instead of the {@link #address() address}'s host, or null for
	 * that host. The client still connects to the address and announces the port it connects to.
	 */
	@Nullable String virtualHost;

	/**
	 * Local loopback address the client's socket binds to before connecting, or null for the system's choice.
	 * The engine has checked that this machine can bind it and that the joined process sees it unchanged.
	 */
	@Nullable InetAddress sourceAddress;

	/**
	 * Returns where a worker connects to.
	 *
	 * @return the {@link #workerAddress() worker address}, or the {@link #address() address} without one
	 */
	public @NotNull InetSocketAddress workerTarget() {
		return workerAddress == null ? address : workerAddress;
	}

	/**
	 * Returns the host the client writes into its handshake, wherever it connects from.
	 *
	 * @return the {@link #virtualHost() virtual host}, or the {@link #address() address}'s host without one
	 */
	public @NotNull String announcedHost() {
		return virtualHost == null ? address.getHostString() : virtualHost;
	}
}
