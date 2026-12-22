package me.whereareiam.anvil.player.library;

import me.whereareiam.anvil.player.CleanupFailures;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The protocol libraries of one engine: creates each installed library the first time a player selects it, reads
 * each library's releases once, and closes the libraries it created.
 */
public final class ProtocolLibraries implements AutoCloseable {
	private final @NotNull ProtocolLibraryRegistry registry;
	private final @NotNull ProtocolLibraryContext context;
	private final @NotNull Map<String, Path> additionalReleases;
	private final Map<String, List<ProtocolRelease>> releases = new ConcurrentHashMap<>();
	// Guarded by itself rather than the player service, so player creation never waits behind closing managers.
	private final Map<String, ProtocolLibrary> created = new LinkedHashMap<>();
	private boolean closed;

	/**
	 * Creates the libraries of one engine without creating any library.
	 *
	 * @param registry installed protocol libraries
	 * @param context inputs every library receives; each library's own additional release data replaces its
	 * {@link ProtocolLibraryContext#additionalReleases() additionalReleases}
	 * @param additionalReleases user-supplied release data file by library identifier
	 */
	public ProtocolLibraries(
			@NotNull ProtocolLibraryRegistry registry,
			@NotNull ProtocolLibraryContext context,
			@NotNull Map<String, Path> additionalReleases
	) {
		this.registry = registry;
		this.context = context;
		this.additionalReleases = Map.copyOf(additionalReleases);
	}

	/**
	 * Returns the library with the given identifier, creating it the first time.
	 *
	 * @param id installed library identifier
	 * @return the library, created once per engine
	 * @throws IllegalStateException when the libraries are closed
	 */
	public @NotNull ProtocolLibrary library(@NotNull String id) {
		synchronized (created) {
			if (closed) throw new IllegalStateException("Cannot use the player service after it is closed");

			ProtocolLibrary library = created.get(id);
			if (library != null) return library;

			library = registry.require(id).create(context(id));
			created.put(id, library);
			return library;
		}
	}

	/**
	 * Returns the releases of one installed library, read once and without creating the library.
	 *
	 * @param id installed library identifier
	 * @return the library's releases, its additional ones included
	 * @throws IllegalArgumentException when the library is not installed or its additional release data is invalid
	 */
	public @NotNull List<ProtocolRelease> releases(@NotNull String id) {
		return releases.computeIfAbsent(id, key -> List.copyOf(registry.require(key).releases(context(key))));
	}

	/**
	 * Closes every library created so far and refuses later ones.
	 */
	@Override
	public void close() {
		List<ProtocolLibrary> closing;
		synchronized (created) {
			closed = true;
			closing = List.copyOf(created.values());
			created.clear();
		}

		Throwable failure = null;
		for (ProtocolLibrary library : closing) failure = CleanupFailures.attempt(library::close, failure);
		CleanupFailures.rethrow(failure);
	}

	private ProtocolLibraryContext context(String id) {
		return context.toBuilder().additionalReleases(additionalReleases.get(id)).build();
	}
}
