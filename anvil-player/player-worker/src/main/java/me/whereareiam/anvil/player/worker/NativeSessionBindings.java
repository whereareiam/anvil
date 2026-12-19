package me.whereareiam.anvil.player.worker;

import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Rebinds one player's listeners across its native session generations and owns their cleanup: a generation's
 * listeners are released when its connection ends or a new session replaces it. A library whose players have native
 * sessions implements {@code PlayerBindingContext.bindNativeSession} with {@link #register(Function)} and
 * {@code bindConnection} with {@link #registerConnection(Supplier)}, attaches each session it opens before connecting
 * it, and ends the session when its connection ends. Each session is one connection of the player's
 * {@link ConnectionBindings}; a library without native sessions uses those directly.
 *
 * <pre>{@code
 * NativeSessionBindings<ClientSession> bindings = new NativeSessionBindings<>();
 * ClientSession session = client.open(login, listener);
 * bindings.attach(session);
 * client.connect(session);
 * ...
 * bindings.end(session); // when the connection ended
 * }</pre>
 *
 * @param <S> the library's native session type
 */
public final class NativeSessionBindings<S> implements AutoCloseable {
	private final ConnectionBindings connections = new ConnectionBindings();
	private @Nullable S current;

	/**
	 * Registers a listener that runs for the current session, if any, and for every session attached later; the
	 * subscription it returns for a session closes when that session's generation ends.
	 *
	 * @param listener binds the listener to one native session
	 * @return subscription removing the listener and closing its current binding
	 * @throws IllegalStateException when the bindings are closed
	 */
	public synchronized @NotNull Subscription register(@NotNull Function<S, Subscription> listener) {
		return connections.register(() -> listener.apply(attached()));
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
}
