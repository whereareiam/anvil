package me.whereareiam.anvil.workbench.protocol.connection.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Carries a connection to a port on the workbench's loopback.
 */
@Value
public class Tunnel implements SessionConnection {
	/**
	 * The engine's token.
	 */
	@NotNull String token;

	/**
	 * The engine's session.
	 */
	@NotNull String session;

	/**
	 * The port.
	 */
	int port;
}
