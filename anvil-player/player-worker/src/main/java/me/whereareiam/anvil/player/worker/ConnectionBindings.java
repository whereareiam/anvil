package me.whereareiam.anvil.player.worker;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Runs one player's connection listeners for each of its connections and owns their cleanup: a connection's
 * listeners are released when it ends or a new connection replaces it. A library's player implements
 * {@code PlayerBindingContext.bindConnection} with {@link #register(Supplier)}, {@linkplain #start() starts} each
 * connection before it logs in and {@linkplain #end() ends} it when it closes. A library whose players have native
 * sessions does so through {@link NativeSessionBindings}, which follows its sessions with these bindings.
 *
 * <pre>{@code
 * ConnectionBindings connections = new ConnectionBindings();
 * connections.start(); // before the connection logs in
 * ...
 * connections.end(); // when the connection closed
 * }</pre>
 */
public final class ConnectionBindings implements AutoCloseable {
	private final List<Registration> registrations = new ArrayList<>();
	private boolean connected;
	private boolean closed;

	/**
	 * Registers a listener that runs for the current connection, if any, and for every connection started later; the
	 * subscription it returns for a connection closes when that connection ends.
	 *
	 * @param listener starts the state of one connection and returns what ends it
	 * @return subscription removing the listener and closing its current binding
	 * @throws IllegalStateException when the bindings are closed
	 */
	public synchronized @NotNull Subscription register(@NotNull Supplier<Subscription> listener) {
		if (closed) throw new IllegalStateException("Connection bindings are closed");

		Registration registration = new Registration(listener);
		if (connected) registration.active = listener.get();

		registrations.add(registration);

		return registration;
	}

	/**
	 * Starts a new connection: the previous connection's bindings close and every listener binds to the new one. When
	 * a listener fails, the bindings made for the connection are closed, the connection ends and the failure is
	 * rethrown.
	 *
	 * @throws IllegalStateException when the bindings are closed
	 */
	public synchronized void start() {
		if (closed) throw new IllegalStateException("Connection bindings are closed");

		connected = false;
		detach();
		connected = true;

		try {
			for (Registration registration : List.copyOf(registrations))
				registration.active = registration.listener.get();
		} catch (RuntimeException | Error failure) {
			connected = false;
			try {
				detach();
			} catch (RuntimeException | Error cleanup) {
				if (failure != cleanup) failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}

	/**
	 * Ends the current connection, if any; the next connection that starts binds the listeners again.
	 */
	public synchronized void end() {
		if (closed || !connected) return;

		connected = false;
		detach();
	}

	/**
	 * Closes every current binding and refuses later registrations and connections.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;
		connected = false;

		try {
			detach();
		} finally {
			registrations.clear();
		}
	}

	private void detach() {
		Throwable failure = null;
		for (Registration registration : List.copyOf(registrations).reversed()) {
			try {
				registration.detach();
			} catch (RuntimeException | Error cleanup) {
				if (failure == null) {
					failure = cleanup;
					continue;
				}
				if (cleanup != failure) failure.addSuppressed(cleanup);
			}
		}

		if (failure instanceof RuntimeException exception) throw exception;
		if (failure instanceof Error error) throw error;
	}

	@RequiredArgsConstructor
	private final class Registration implements Subscription {
		private final Supplier<Subscription> listener;
		private @Nullable Subscription active;

		private void detach() {
			Subscription previous = active;
			active = null;
			if (previous != null) previous.close();
		}

		@Override
		public void close() {
			synchronized (ConnectionBindings.this) {
				registrations.remove(this);
				detach();
			}
		}
	}
}
