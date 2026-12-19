package me.whereareiam.anvil.player.worker;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One player's native sessions and the listeners bound across their generations, with their cleanup: a generation's
 * listeners are released when its connection ends or a new session replaces it. A library whose players have native
 * sessions implements {@code PlayerBindingContext.sessions} with {@link #sessions(SessionPort)} and
 * {@code bindConnection} with {@link #registerConnection(Supplier)}, attaches each session it opens before connecting
 * it, and ends the session when its connection ends. Each session is one connection of the player's
 * {@link ConnectionBindings}; a library without native sessions uses those directly.
 *
 * <p>These bindings are the one place that checks a port's session type against the library's: they know the class
 * of the library's sessions and hand them to a port's binding only through that port's class, so no cast reaches the
 * library or the extension.</p>
 *
 * <pre>{@code
 * NativeSessionBindings<ClientSession> bindings = new NativeSessionBindings<>(ClientSession.class, client::connected);
 * ClientSession session = client.open(login, listener);
 * bindings.attach(session);
 * client.connect(session);
 * ...
 * bindings.end(session); // when the connection ended
 * }</pre>
 *
 * @param <S> the library's native session type
 */
@RequiredArgsConstructor
public final class NativeSessionBindings<S> implements AutoCloseable {
	/**
	 * The class of the library's sessions, which a port's session type must accept.
	 */
	private final @NotNull Class<S> sessionType;
	/**
	 * Whether a session has an open connection, as only the library can tell.
	 */
	private final @NotNull Predicate<S> connected;
	private final ConnectionBindings connections = new ConnectionBindings();
	private volatile @Nullable S current;

	/**
	 * Returns the player's sessions for a port that works on them, typed by the port.
	 *
	 * @param port the adapter that works on the library's sessions
	 * @param <T> the port's session type
	 * @return the sessions, handed out through the port's session class
	 * @throws ProtocolUnavailableException when the library's sessions are not of the port's session type
	 */
	public <T> @NotNull NativeSessions<T> sessions(@NotNull SessionPort<T> port) {
		Class<T> type = port.sessionType();
		if (!type.isAssignableFrom(sessionType))
			throw new ProtocolUnavailableException("requires native session " + type.getName()
					+ ", but the player's sessions are " + sessionType.getName());

		return new Sessions<>(type);
	}

	/**
	 * Registers a listener that follows the player's connections without their sessions: it runs for the current
	 * session, if any, and for every session attached later.
	 *
	 * @param listener starts the state of one connection and returns what ends it
	 * @return subscription removing the listener and closing its current binding
	 * @throws IllegalStateException when the bindings are closed
	 */
	public synchronized @NotNull Subscription registerConnection(@NotNull Supplier<Subscription> listener) {
		return connections.register(listener);
	}

	/**
	 * Makes a session the current generation: the previous generation's bindings close and every listener binds to
	 * the session. Attaching the current session again changes nothing. When a listener fails, the bindings made for
	 * the session are closed and the failure is rethrown.
	 *
	 * @param session the native session the player opened
	 * @throws IllegalStateException when the bindings are closed
	 */
	public synchronized void attach(@NotNull S session) {
		if (session == current) return;

		current = session;
		try {
			connections.start();
		} catch (RuntimeException | Error failure) {
			current = null;
			throw failure;
		}
	}

	/**
	 * Ends the generation of a session whose connection ended; the next session that attaches binds the listeners
	 * again. A session that is no longer current changes nothing.
	 *
	 * @param session the session whose connection ended
	 */
	public synchronized void end(@NotNull S session) {
		if (session != current) return;

		current = null;
		connections.end();
	}

	/**
	 * Closes every current binding and refuses later registrations and sessions.
	 */
	@Override
	public synchronized void close() {
		current = null;
		connections.close();
	}

	/**
	 * Returns the session the connection bindings run for; they run only while one is attached.
	 */
	private @NotNull S attached() {
		S session = current;
		if (session == null) throw new IllegalStateException("No native session is attached");

		return session;
	}

	/**
	 * The player's sessions as one port sees them: each session leaves through the port's class.
	 */
	@RequiredArgsConstructor
	private final class Sessions<T> implements NativeSessions<T> {
		private final Class<T> type;

		@Override
		public @NotNull T current() {
			S session = current;
			if (session == null || !connected.test(session)) throw new IllegalStateException("The player is not connected");

			return type.cast(session);
		}

		@Override
		public boolean isCurrent(@NotNull T session) {
			return session == current;
		}

		@Override
		public @NotNull Subscription bind(@NotNull Function<T, Subscription> listener) {
			synchronized (NativeSessionBindings.this) {
				return connections.register(() -> listener.apply(type.cast(attached())));
			}
		}
	}
}
