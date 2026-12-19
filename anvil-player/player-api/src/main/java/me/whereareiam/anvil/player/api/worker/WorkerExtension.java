package me.whereareiam.anvil.player.api.worker;

import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.ServiceLoader;

/**
 * Installs capability-owned behavior into the native worker of a protocol library. An extension reaches the player
 * through its {@link PlayerBindingContext#protocol(Class) protocol} and, when it has segments of its own, through the
 * {@link PlayerBindingContext#adapter(Class) adapters} of its ports; a port that works on the library's native
 * sessions is a {@link SessionPort}, for which {@link PlayerBindingContext#sessions(SessionPort)} hands out the
 * player's sessions typed by the port.
 *
 * <p>Extensions are discovered through {@link ServiceLoader} from
 * {@code META-INF/services/me.whereareiam.anvil.player.api.worker.WorkerExtension}
 * inside the worker. A worker installs an extension when the extension targets the worker's library (or any
 * library). An extension whose binding fails to link against the loaded library release, for example with a
 * {@link NoClassDefFoundError}, is reported as unavailable with the missing member instead of failing the player. So is an extension whose
 * {@link PlayerBindingContext#adapter(Class) adapter lookup} fails with {@link ProtocolUnavailableException}
 * because no segment selected for the loaded release provides its port, or the segment does not link, and one whose
 * {@link PlayerBindingContext#sessions(SessionPort) session lookup} fails because the player's sessions are not of
 * the port's type, or it has none.</p>
 *
 * <p>An extension takes every release-specific implementation from that lookup while it binds a player, never
 * from a service lookup of its own, and its constructor loads nothing: a worker creates every discovered
 * extension before it knows which ones it installs.</p>
 *
 * <pre>{@code
 * public final class ExampleExtension implements WorkerExtension {
 *     public String id() { return "example.capability"; }
 *     public Optional<String> libraryId() { return Optional.of("mcprotocol"); }
 *     public WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations) {
 *         ExamplePackets<?> packets = player.adapter(ExamplePackets.class);
 *         operations.register(ExampleOperations.PING, ignored -> null);
 *         return () -> { };
 *     }
 * }
 * }</pre>
 */
public interface WorkerExtension {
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
	 * Creates isolated state and handlers for one player before that player is exposed.
	 * Operations may be registered only during the player-binding phase. Their IDs must be
	 * namespaced and unique across that player's bindings. The worker enforces these restrictions and owns
	 * schema conversion and response validation.
	 *
	 * @param player the player's lifecycle, protocols, adapters, native sessions and event delivery for this binding
	 * @param operations typed operation registration for this player
	 * @return owned binding closed on player destruction or rollback after a later binding fails
	 */
	@NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations);
}
