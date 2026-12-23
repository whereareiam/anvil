package me.whereareiam.anvil.workbench.server.session;

import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The sessions open on the workbench. Closing them ends every engine's processes, so none outlives the workbench.
 */
public final class EngineSessions implements AutoCloseable {
	private final Map<String, EngineSession> sessions = new HashMap<>();
	private boolean closed;

	/**
	 * Opens a session for an engine that greeted the workbench.
	 *
	 * @param token token of the engine, which its further connections must present too
	 * @param engine name the engine paired with
	 * @param events sends the engine what happens in its session
	 * @return the open session, which its owner ends through {@link #end(EngineSession)}
	 * @throws IllegalStateException when the workbench is closing
	 */
	public synchronized @NotNull EngineSession open(
			@NotNull String token,
			@NotNull String engine,
			@NotNull Consumer<ServerMessage> events
	) {
		if (closed) throw new IllegalStateException("The workbench is closing");

		EngineSession session = new EngineSession(token, engine, events);
		sessions.put(session.id(), session);

		return session;
	}

	/**
	 * Returns an engine's session.
	 *
	 * @param id session ID the engine named
	 * @param token token the engine presented
	 * @return the session, or null when that engine has none open under the ID
	 */
	public synchronized @Nullable EngineSession find(@NotNull String id, @NotNull String token) {
		EngineSession session = sessions.get(id);
		return session != null && session.openedBy(token) ? session : null;
	}

	/**
	 * Ends a session and releases everything it holds.
	 *
	 * @param session the session
	 */
	public void end(@NotNull EngineSession session) {
		session.close();
		synchronized (this) {
			sessions.remove(session.id());
		}
	}

	/**
	 * Ends every session; none can be opened afterwards.
	 */
	@Override
	public void close() {
		for (EngineSession session : refuseFurther()) end(session);
	}

	private synchronized List<EngineSession> refuseFurther() {
		closed = true;
		return List.copyOf(sessions.values());
	}
}
