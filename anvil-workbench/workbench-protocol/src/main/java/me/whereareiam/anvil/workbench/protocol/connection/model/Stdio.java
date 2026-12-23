package me.whereareiam.anvil.workbench.protocol.connection.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Carries the standard output and input of a process.
 */
@Value
public class Stdio implements SessionConnection {
	/**
	 * The engine's token.
	 */
	@NotNull String token;

	/**
	 * The engine's session.
	 */
	@NotNull String session;

	/**
	 * Handle of the process.
	 */
	@NotNull String handle;
}
