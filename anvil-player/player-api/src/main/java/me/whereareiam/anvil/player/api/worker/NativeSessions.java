package me.whereareiam.anvil.player.api.worker;

import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

/**
 * One player's native sessions, typed by the {@link SessionPort} they were asked for through
 * {@link PlayerBindingContext#sessions(SessionPort)}. Each session is one connection generation of the player: a
 * reconnect replaces it, so a binding never keeps a session beyond its generation and checks a callback against
 * {@link #isCurrent(Object)} before acting on it. Only segmented code reaches native sessions; bindings that speak
 * the player's {@link PlayerBindingContext#protocol(Class) protocol} follow connections through
 * {@link PlayerBindingContext#bindConnection(java.util.function.Supplier) bindConnection}.
 *
 * <p>The extension captures the port's session type in a generic method, so the sessions and the adapter agree
 * without a cast:</p>
 *
 * <pre>{@code
 * public WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations) {
 *     TeleportPackets<?> packets = player.adapter(TeleportPackets.class);
 *     return bind(player, operations, packets);
 * }
 *
 * private <S> WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations, TeleportPackets<S> packets) {
 *     NativeSessions<S> sessions = player.sessions(packets);
 *     operations.register(TeleportChannel.TELEPORT, target -> {
 *         packets.teleport(sessions.current(), target.x(), target.y(), target.z());
 *         return null;
 *     });
 *     return sessions.bind(session -> packets.listen(session, request -> {
 *         if (sessions.isCurrent(session)) player.emit(TeleportChannel.REQUESTED, request);
 *     }))::close;
 * }
 * }</pre>
 *
 * @param <S> the native session type of the port they were asked for
 */
public interface NativeSessions<S> {
	/**
	 * Returns the player's current connected native session.
	 *
	 * @return native session of the current generation
	 * @throws IllegalStateException when the player is not connected
	 */
	@NotNull S current();

	/**
	 * Tests whether a session is still the player's current generation. Listeners use this check to ignore callbacks
	 * already in flight during a reconnect.
	 *
	 * @param session native session captured when the listener was installed
	 * @return whether the session is still current
	 */
	boolean isCurrent(@NotNull S session);

	/**
	 * Binds native listeners to the current session, if any, and to each session that replaces it, before that
	 * session starts connecting. A session's binding is closed when its connection ends, before the player reports
	 * the disconnect, and at the latest before a replacement is installed; a session that was replaced is never bound
	 * again. Closing the returned subscription also closes the current binding. The listener must not start the
	 * session itself.
	 *
	 * @param listener binds one session and returns what releases its listeners
	 * @return registration that stops binding sessions when closed
	 */
	@NotNull Subscription bind(@NotNull Function<S, Subscription> listener);
}
