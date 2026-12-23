package me.whereareiam.anvil.workbench.protocol.connection.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Carries a connection a workbench process made to an exposed port back to the engine.
 */
@Value
public class Reverse implements SessionConnection {
	/**
	 * The engine's token.
	 */
	@NotNull String token;

	/**
	 * The engine's session.
	 */
	@NotNull String session;

	/**
	 * The waiting connection.
	 */
	@NotNull String id;
}
