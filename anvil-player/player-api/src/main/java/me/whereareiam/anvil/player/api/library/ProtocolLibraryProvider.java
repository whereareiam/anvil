package me.whereareiam.anvil.player.api.library;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * Service-provider interface for one simulated-player protocol library, such as MCProtocolLib.
 *
 * <p>Implementations are discovered through {@link ServiceLoader} from
 * {@code META-INF/services/me.whereareiam.anvil.player.api.library.ProtocolLibraryProvider}. Several
 * libraries may be installed at once; each player selects one from its declaration or from the
 * {@link ProtocolRelease#support(MinecraftVersion) support level} of the
 * releases reported here. Selection reads {@link #releases(ProtocolLibraryContext)} without creating
 * the library, so release data must be cheap and side-effect free.</p>
 *
 * <pre>{@code
 * public final class ExampleLibraryProvider implements ProtocolLibraryProvider {
 *     public String id() { return "example"; }
 *     public List<ProtocolRelease> releases(ProtocolLibraryContext context) { return ExampleReleases.all(); }
 *     public ProtocolLibrary create(ProtocolLibraryContext context, ProtocolWorkerLauncher workers) {
 *         return new ExampleLibrary(context, workers);
 *     }
 * }
 * }</pre>
 */
public interface ProtocolLibraryProvider {
	/**
	 * Returns the stable library identifier used by {@code protocolLibrary} declarations and stored accounts.
	 *
	 * @return non-blank library identifier
	 */
	@NotNull String id();

	/**
	 * Returns every release this library can run, including additional user-supplied releases named by
	 * {@link ProtocolLibraryContext#additionalReleases()}.
	 *
	 * @param context engine-scoped directories, artifact resolution, and optional additional release data
	 * @return immutable releases; each Minecraft version appears in at most one release
	 * @throws IllegalArgumentException when the release data is invalid
	 */
	@NotNull List<ProtocolRelease> releases(@NotNull ProtocolLibraryContext context);

	/**
	 * Creates the scenario-scoped library that owns the clients and worker processes of one scenario's players.
	 * The engine creates it lazily when the scenario's first player selects this library, and scenarios that run at
	 * once each have their own, so what is costly to read is best kept by the provider.
	 *
	 * @param context engine-scoped directories, artifact resolution, and optional additional release data
	 * @param workers starts the library's worker JVMs where the scenario's processes run
	 * @return library instance closed when the scenario finishes, before its processes stop
	 */
	@NotNull ProtocolLibrary create(@NotNull ProtocolLibraryContext context, @NotNull ProtocolWorkerLauncher workers);

	/**
	 * Downloads the files a release needs before its first player, such as its worker's class path, without starting
	 * anything. {@link #create(ProtocolLibraryContext, ProtocolWorkerLauncher) A library} created later with the same
	 * cache directory finds them there. The default downloads nothing, which is right for a library that ships its
	 * releases with it.
	 *
	 * @param context engine-scoped directories, artifact resolution, and optional additional release data
	 * @param release a launchable release out of {@link #releases(ProtocolLibraryContext)}
	 */
	default void download(@NotNull ProtocolLibraryContext context, @NotNull ProtocolRelease release) {
	}

	/**
	 * Returns the edition protocols this library's players speak to worker extensions, such as {@code JavaProtocol}
	 * for the Java Edition. A worker extension reaches each of them through
	 * {@code PlayerBindingContext.protocol(Class)}, and capability composition skips, before any player of the library
	 * exists, every capability that requires a protocol missing here. Like the release data, it is read without
	 * creating the library.
	 *
	 * <pre>{@code
	 * public Set<Class<?>> protocols() {
	 *     return Set.of(JavaProtocol.class);
	 * }
	 * }</pre>
	 *
	 * @return protocol interfaces the players speak, or an empty set for a library whose players run no worker
	 *         extensions
	 */
	default @NotNull Set<Class<?>> protocols() {
		return Set.of();
	}

	/**
	 * Provides an optional login/logout workflow without creating the library or a player.
	 * Offline-only libraries keep the empty default implementation.
	 *
	 * @param accountsDirectory local account store directory
	 * @return library-owned authentication service, when supported
	 */
	default @NotNull Optional<ProtocolAuthentication> authentication(@NotNull Path accountsDirectory) {
		return Optional.empty();
	}
}
