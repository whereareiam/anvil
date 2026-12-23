package me.whereareiam.anvil.player.api.library.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.player.api.library.ProtocolArtifactResolver;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * Engine-scoped inputs supplied to one {@link ProtocolLibraryProvider}.
 */
@Value
@Builder(toBuilder = true)
public class ProtocolLibraryContext {
	/**
	 * Cache root where the scenarios' processes run; the library owns its own subdirectory, and what its
	 * {@link #artifacts} resolve below it lies there too.
	 */
	@NotNull Path cacheDirectory;
	/**
	 * Local account store directory shared by every library.
	 */
	@NotNull Path accountsDirectory;
	/**
	 * Verified artifact resolution shared by the engine.
	 */
	@NotNull ProtocolArtifactResolver artifacts;
	/**
	 * User-supplied release data file in the library's own format, or null when none was configured.
	 * Releases read from it are {@link ProtocolRelease#additional() additional}.
	 */
	@Nullable Path additionalReleases;
}
