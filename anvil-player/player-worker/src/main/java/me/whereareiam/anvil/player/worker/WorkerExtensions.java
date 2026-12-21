package me.whereareiam.anvil.player.worker;

import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * The worker extensions one library's worker runs, and each player's bindings of them. A library creates it once
 * per worker and binds every player it creates; it then reports {@link #capabilities()} and {@link #unavailable()} to
 * the host, which composes only the capabilities installed.
 *
 * <p>An extension is installed when it targets this library or every library. Each extension binds a player through
 * its own scope: its operations are buffered and its listeners, those of its native sessions included, tracked until
 * its binding returns. An extension whose binding fails to link, whose protocol, adapter or native sessions the
 * player lacks, or whose own service lookup fails leaves nothing behind and is reported unavailable with the reason,
 * for this and every later player, without failing the player.</p>
 *
 * <pre>{@code
 * WorkerExtensions extensions = WorkerExtensions.discover(LIBRARY_ID, Set.of("create"));
 * PlayerBindings bindings = extensions.bind(player, protocols);
 * }</pre>
 */
public final class WorkerExtensions {
	private final Set<String> reservedOperations;
	private final Map<String, WorkerExtension> extensions = new LinkedHashMap<>();
	private final Map<String, String> unavailable = new LinkedHashMap<>();

	/**
	 * Discovers the extensions on the worker's class path. A provider class that cannot be loaded is skipped with a
	 * diagnostic on standard error naming the provider where the failure does, because its capability ID is unknown.
	 * A failure to read the provider configuration itself ends the discovery with the same diagnostic.
	 *
	 * @param libraryId the library whose worker runs the extensions
	 * @param reservedOperations operation IDs the library's own transport uses, which no extension may register
	 * @return the extensions selected for this worker
	 * @throws IllegalStateException when two selected extensions share a capability ID
	 */
	public static @NotNull WorkerExtensions discover(@NotNull String libraryId, @NotNull Set<String> reservedOperations) {
		List<WorkerExtension> discovered = new ArrayList<>();
		Iterator<ServiceLoader.Provider<WorkerExtension>> providers = ServiceLoader.load(WorkerExtension.class)
				.stream()
				.iterator();
		while (hasNext(providers)) {
			try {
				discovered.add(providers.next().get());
			} catch (ServiceConfigurationError | LinkageError failure) {
				warnSkipped(failure);
			}
		}

		return new WorkerExtensions(libraryId, reservedOperations, discovered);
	}

	private static boolean hasNext(Iterator<?> providers) {
		try {
			return providers.hasNext();
		} catch (ServiceConfigurationError | LinkageError failure) {
			warnSkipped(failure);
			return false;
		}
	}

	private static void warnSkipped(Throwable failure) {
		System.err.println("[Anvil] Warning: skipped a worker extension that cannot be loaded: "
				+ loadFailure(failure));
	}

	/**
	 * Selects extensions from explicit candidates.
	 *
	 * @param libraryId the library whose worker runs the extensions
	 * @param reservedOperations operation IDs the library's own transport uses, which no extension may register
	 * @param candidates extensions of any library
	 * @throws IllegalStateException when two candidates of this worker share a capability ID
	 */
	public WorkerExtensions(
			@NotNull String libraryId,
			@NotNull Set<String> reservedOperations,
			@NotNull Collection<? extends WorkerExtension> candidates
	) {
		this.reservedOperations = Set.copyOf(reservedOperations);
		for (WorkerExtension candidate : candidates) {
			boolean otherLibrary = candidate.libraryId().filter(library -> !library.equals(libraryId)).isPresent();
			if (otherLibrary) continue;
			if (extensions.putIfAbsent(candidate.id(), candidate) != null)
				throw new IllegalStateException("Duplicate worker capability: " + candidate.id());
		}
	}

	/**
	 * Binds every installed extension to a player. An extension that is unavailable to the player is removed from
	 * the installed extensions; any other failure closes the completed bindings and is rethrown.
	 *
	 * @param player the player's lifecycle, sessions, events and adapters
	 * @param protocols the protocols the player speaks, whose scoped views each extension receives
	 * @return the player's bindings and operations
	 */
	public synchronized @NotNull PlayerBindings bind(
			@NotNull PlayerBindingContext player,
			@NotNull WorkerProtocols protocols
	) {
		var bindings = new PlayerBindings(reservedOperations);
		return CleanupFailures.undoing(bindings::close, () -> {
			for (WorkerExtension extension : List.copyOf(extensions.values())) {
				String failure = bindings.bind(extension, player, protocols);
				if (failure == null) continue;

				String id = extension.id();
				extensions.remove(id);
				unavailable.put(id, failure);
			}

			bindings.installed();
			return bindings;
		});
	}

	/**
	 * Returns the capabilities installed for new players.
	 *
	 * @return immutable capability IDs
	 */
	public synchronized @NotNull Set<String> capabilities() {
		return Set.copyOf(extensions.keySet());
	}

	/**
	 * Returns the capabilities that cannot be installed, with the reason for each.
	 *
	 * @return immutable reasons keyed by capability ID
	 */
	public synchronized @NotNull Map<String, String> unavailable() {
		return Map.copyOf(unavailable);
	}

	/**
	 * Returns why an extension cannot be bound or loaded: a protocol's own reason, else the failure's type and message.
	 */
	static @NotNull String reason(@NotNull Throwable failure) {
		if (failure instanceof ProtocolUnavailableException) return failure.getMessage();

		return failure.getClass().getSimpleName() + ": " + failure.getMessage();
	}

	private static String loadFailure(Throwable failure) {
		Throwable cause = failure;
		while (cause.getCause() != null) cause = cause.getCause();
		if (cause == failure) return reason(failure);

		// A service failure names the provider; its root cause names what the provider could not link against.
		return reason(failure) + " (" + reason(cause) + ")";
	}
}
