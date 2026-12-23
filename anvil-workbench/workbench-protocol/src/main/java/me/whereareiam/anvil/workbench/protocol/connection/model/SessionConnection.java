package me.whereareiam.anvil.workbench.protocol.connection.model;

import org.jetbrains.annotations.NotNull;

/**
 * A connection that belongs to a session the engine opened by greeting the workbench on a control connection. It ends
 * with that session, and reaches only what that session holds.
 */
public sealed interface SessionConnection extends EngineConnection permits Stdio, Stderr, Upload, Tunnel, Reverse {
	/**
	 * Returns the session the connection belongs to.
	 *
	 * @return session ID the workbench's greeting named
	 */
	@NotNull String session();
}
