package me.whereareiam.anvil.workbench.server.request;

import me.whereareiam.anvil.api.java.local.model.LocalJavaExecutable;
import me.whereareiam.anvil.api.java.local.model.LocalJavaHome;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.environment.paths.PathConfinement;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

/**
 * Decides which paths of the workbench's machine an engine may name. An engine works in the workbench's work directory,
 * downloads into its cache and reads what lies there or what engines stored, so every other path is refused before
 * anything touches it: the machine's own files, and the workbench's secrets beside those folders.
 *
 * <p>A path that leaves its folder through a symbolic link is refused too, because a container can leave one in its
 * workspace. Java runs on the machine for an engine only where the operator lets processes run there.</p>
 */
final class EnginePaths {
	private final @NotNull ServerSettings settings;
	private final @NotNull Path work;
	private final @NotNull Path cache;
	private final @NotNull Path store;

	EnginePaths(@NotNull ServerSettings settings) {
		this.settings = settings;
		this.work = settings.workDirectory();
		this.cache = settings.cacheDirectory();
		this.store = settings.storeDirectory();
	}

	/**
	 * Returns a path an engine lays out, fills or deletes, which must lie in the work directory.
	 */
	@NotNull Path work(@NotNull Path path) {
		return within(path, List.of(work));
	}

	/**
	 * Returns a path an engine downloads to, which must lie in the cache.
	 */
	@NotNull Path cached(@NotNull Path path) {
		return within(path, List.of(cache));
	}

	/**
	 * Returns a path an engine has the workbench read, copy or run.
	 */
	@NotNull Path readable(@NotNull Path path) {
		return within(path, List.of(store, cache, work));
	}

	/**
	 * Checks an asset's source, which names a path only when it is a file.
	 */
	void source(@NotNull AssetSource source) {
		if (source.path() != null) readable(source.path());
	}

	/**
	 * Checks where Java comes from: an installation the engine names by its path is run to learn what it is.
	 */
	@Nullable JavaSource java(@Nullable JavaSource source) {
		switch (source) {
			case LocalJavaHome home -> runnable(home.home());
			case LocalJavaExecutable executable -> runnable(executable.executable());
			case null, default -> {
				// An archive names no path, and is run only by a request that requires local execution.
			}
		}

		return source;
	}

	private void runnable(Path path) {
		requireLocalExecution();
		readable(path);
	}

	/**
	 * Refuses what would run a program on the machine itself, unless the operator allows that.
	 */
	void requireLocalExecution() {
		if (!settings.executions().contains(ServerSettings.LOCAL))
			throw new WorkbenchException("Workbench '" + settings.name() + "' runs no Java on its machine for an engine: its "
					+ "operator allows only execution = " + settings.executions());
	}

	private Path within(Path path, List<Path> roots) {
		Path named = path.normalize();
		for (Path root : roots)
			if (named.isAbsolute() && PathConfinement.encloses(root, named) && staysInside(root, named)) return named;

		throw new WorkbenchException("Workbench '" + settings.name() + "' refuses the path " + path
				+ ", which lies outside the folders it shares with engines");
	}

	/**
	 * Tells whether the part of a path that exists stays inside the root once its symbolic links are followed.
	 */
	private static boolean staysInside(Path root, Path path) {
		if (!Files.exists(root)) return true;

		Path existing = path;
		while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) existing = existing.getParent();
		try {
			return PathConfinement.encloses(root.toRealPath(), existing.toRealPath());
		} catch (IOException unreadable) {
			throw new UncheckedIOException("Could not follow " + path, unreadable);
		}
	}
}
