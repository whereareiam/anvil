package me.whereareiam.anvil.player.api.worker;

import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.ServiceLoader;

/**
 * Installs capability-owned behavior into the native worker of a protocol library.
 * The generic type is the library's actual native session type, not an Anvil packet abstraction, or
 * {@link NoNativeSession} for an extension that needs no native session, as every extension that reaches the player
 * only through its {@link PlayerBindingContext#protocol(Class) protocol} and {@link PlayerBindingContext#adapter(Class)
 * adapters} does.
 *
 * <p>Extensions are discovered through {@link ServiceLoader} from
 * {@code META-INF/services/me.whereareiam.anvil.player.api.worker.WorkerExtension}
 * inside the worker. A worker installs an extension when the extension targets the worker's library
 * (or any library) and either needs no native session or accepts the worker's native session type. An extension
 * whose binding fails to link against the loaded library release, for example with a {@link NoClassDefFoundError},
 * is reported as unavailable with the missing member instead of failing the player. So is an extension whose
 * {@link PlayerBindingContext#adapter(Class) adapter lookup} fails with {@link ProtocolUnavailableException}
 * because no segment selected for the loaded release provides its port, or the segment does not link.</p>
 *
 * <p>An extension takes every release-specific implementation from that lookup while it binds a player, never
 * from a service lookup of its own, and its constructor loads nothing: a worker creates every discovered
 * extension before it knows which ones it installs.</p>
 *
 * <pre>{@code
 * public final class ExampleExtension implements WorkerExtension<NoNativeSession> {
 *     public String id() { return "example.capability"; }
 *     public Optional<String> libraryId() { return Optional.of("mcprotocol"); }
 *     public Class<NoNativeSession> nativeSessionType() { return NoNativeSession.class; }
 *     public WorkerBinding bind(PlayerBindingContext<NoNativeSession> player, OperationRegistry operations) {
 *         ExamplePackets<?> packets = player.adapter(ExamplePackets.class);
 *         operations.register(ExampleOperations.PING, ignored -> null);
 *         return () -> { };
 *     }
 * }
 * }</pre>
 *
 * @param <S> native session type accepted by this extension, or {@link NoNativeSession}
 */
public interface WorkerExtension<S> {
	/**
	 * Returns the capability ID also declared by the host-side provider.
	 *
	 * @return stable capability ID
	 */
	@NotNull String id();

	/**
	 * Returns the protocol library this extension targets. An extension that reaches the player only through its
	 * {@link PlayerBindingContext#protocol(Class) protocol}, such as the built-in Java Edition extensions, works with
	 * every library that speaks that protocol and keeps this default; one that needs a library's own adapters names
	 * that library.
	 *
	 * @return library identifier, or empty when the extension works with every library
	 */
	default @NotNull Optional<String> libraryId() {
		return Optional.empty();
	}

	/**
	 * Returns the native session type this binding uses. {@link NoNativeSession} means the extension needs no native
	 * session: every worker accepts it, and its binding context hands out no session. Any other type is accepted when
	 * it is assignable from the worker's own session type, so a supertype such as a session interface may be
	 * declared, and refused by a worker whose players have no native sessions.
	 *
	 * @return native session class, or {@code NoNativeSession.class}
	 */
	@NotNull Class<S> nativeSessionType();

	/**
	 * Creates isolated state and handlers for one player before that player is exposed.
	 * Operations may be registered only during the player-binding phase. Their IDs must be
	 * namespaced and unique across that player's bindings. The worker enforces these restrictions and owns
	 * schema conversion and response validation.
	 *
	 * @param player native lifecycle, session access, and event delivery for this player's binding
	 * @param operations typed operation registration for this player
	 * @return owned binding closed on player destruction or rollback after a later binding fails
	 */
	@NotNull WorkerBinding bind(@NotNull PlayerBindingContext<S> player, @NotNull OperationRegistry operations);
}
