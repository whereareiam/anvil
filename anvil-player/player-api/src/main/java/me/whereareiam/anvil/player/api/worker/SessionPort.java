package me.whereareiam.anvil.player.api.worker;

import org.jetbrains.annotations.NotNull;

/**
 * A library-neutral port whose adapters work on the library's native sessions, such as the port of an external
 * capability that sends packets the player's protocol does not model. Each segment implements the port for the
 * sessions of its own releases, so the port, not the extension that uses it, knows their type: an extension passes
 * the adapter it took from {@link PlayerBindingContext#adapter(Class)} to
 * {@link PlayerBindingContext#sessions(SessionPort)} and receives the player's sessions typed for that adapter.
 *
 * <pre>{@code
 * public interface TeleportPackets<S> extends SessionPort<S> {
 *     void teleport(S session, double x, double y, double z);
 *     Subscription listen(S session, Consumer<TeleportRequest> listener);
 * }
 *
 * public final class TeleportPacketsAdapter implements TeleportPackets<ClientSession> {
 *     public Class<ClientSession> sessionType() { return ClientSession.class; }
 *     ...
 * }
 * }</pre>
 *
 * @param <S> the native session type the segment's adapter works on
 */
public interface SessionPort<S> {
	/**
	 * Returns the class of the native sessions this adapter works on. A player hands out its sessions for the adapter
	 * when its library's session class is this class or a subtype of it, so a segment may name a session interface
	 * its releases implement.
	 *
	 * @return native session class
	 */
	@NotNull Class<S> sessionType();
}
