package me.whereareiam.anvil.player.api.worker;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The native session type of what has no native session: a {@link WorkerExtension} that needs none, because it
 * reaches the player only through its protocol, its lifecycle and its events, and a library whose players have no
 * native sessions, such as an in-process test library. Nothing creates one, so a
 * {@code PlayerBindingContext<NoNativeSession>} hands out no session and follows the player's connections only
 * through {@link PlayerBindingContext#bindConnection bindConnection}.
 *
 * <p>A worker installs an extension whose {@link WorkerExtension#nativeSessionType()} is this class for every
 * library, whatever its native session type. An extension that names a real session type is installed only by a
 * library whose sessions are of that type, never by one whose session type is this class.</p>
 *
 * <pre>{@code
 * public final class ExampleExtension implements WorkerExtension<NoNativeSession> {
 *     public Class<NoNativeSession> nativeSessionType() { return NoNativeSession.class; }
 *     ...
 * }
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NoNativeSession {
}
