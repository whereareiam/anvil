package me.whereareiam.anvil.workbench.protocol.connection.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Carries the standard error of a JVM started outside managed execution.
 */
@Value
public class Stderr implements SessionConnection {
	/**
	 * The engine's token.
	 */
	@NotNull String token;

	/**
	 * The engine's session.
	 */
	@NotNull String session;

	/**
	 * Handle of the JVM.
	 */
	@NotNull String handle;
}
