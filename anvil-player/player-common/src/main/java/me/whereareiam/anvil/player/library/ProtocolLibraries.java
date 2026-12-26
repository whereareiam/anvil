package me.whereareiam.anvil.player.library;

import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The protocol libraries installed for one engine: reads each library's releases once and opens the libraries of each
 * scenario.
 */
public final class ProtocolLibraries {
	private final @NotNull ProtocolLibraryRegistry registry;
	private final @NotNull ProtocolLibraryContext context;
	private final @NotNull Map<String, Path> additionalReleases;
	private final Map<String, List<ProtocolRelease>> releases = new ConcurrentHashMap<>();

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
	 * Opens the libraries of one scenario without creating any library.
	 *
	 * @param workers starts the libraries' worker JVMs where the scenario's processes run
	 * @return the scenario's libraries, owned by the caller
	 */
	public @NotNull ScenarioLibraries open(@NotNull ProtocolWorkerLauncher workers) {
		return new ScenarioLibraries(id -> registry.require(id).create(context(id), workers));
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
	 * Downloads the files of one release without creating its library.
	 *
	 * @param id installed library identifier
	 * @param release release of that library that can be launched
	 * @throws IllegalArgumentException when the library is not installed
	 */
	public void download(@NotNull String id, @NotNull ProtocolRelease release) {
		registry.require(id).download(context(id), release);
	}

	private ProtocolLibraryContext context(String id) {
		return context.toBuilder().additionalReleases(additionalReleases.get(id)).build();
	}
}
