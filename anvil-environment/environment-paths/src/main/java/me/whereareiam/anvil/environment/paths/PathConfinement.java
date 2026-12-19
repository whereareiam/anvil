package me.whereareiam.anvil.environment.paths;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Tells whether a path stays inside a root directory, the one check every part of Anvil that resolves a path it was
 * given below a directory it owns makes before it touches the file system: a cache namespace, an archive entry, a
 * scenario's workspace path or a process directory.
 *
 * <p>The checks compare paths as names, after {@link Path#normalize() normalizing} them; they never follow symbolic
 * links. A caller that must not pass through a link checks the links on its way itself.</p>
 *
 * <pre>{@code
 * Path workspace = Path.of("/runs/lobby");
 * PathConfinement.confines(workspace, Path.of("plugins/config.yml"));    // true
 * PathConfinement.confines(workspace, Path.of("../other/config.yml"));   // false
 * PathConfinement.below(workspace, Path.of("/runs/lobby/plugins"));      // true
 * PathConfinement.encloses(workspace, Path.of("/runs/lobby"));           // true, the root encloses itself
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PathConfinement {
	/**
	 * Tells whether a relative path stays inside a root at every step: it is not absolute, and none of its names
	 * leads back up, so neither the path nor a directory it passes through lies outside the root. A path such as
	 * {@code a/../b} is refused even though it ends inside the root, because it names a parent.
	 *
	 * @param root     the directory the path is resolved against
	 * @param relative the path to resolve
	 * @return whether every step of the path stays inside the root
	 */
	public static boolean confines(@NotNull Path root, @NotNull Path relative) {
		if (relative.isAbsolute()) return false;

		Path current = root.normalize();
		for (Path name : relative) {
			Path next = current.resolve(name).normalize();
			if (next.getNameCount() < current.getNameCount() || !next.startsWith(current)) return false;

			current = next;
		}

		return true;
	}

	/**
	 * Tells whether a path lies strictly below a root: inside it, and not the root itself.
	 *
	 * @param root the directory
	 * @param path the path, absolute when the root is
	 * @return whether the normalized path lies below the normalized root
	 */
	public static boolean below(@NotNull Path root, @NotNull Path path) {
		Path normalizedRoot = root.normalize();
		Path normalized = path.normalize();

		return normalized.startsWith(normalizedRoot) && !normalized.equals(normalizedRoot);
	}

	/**
	 * Tells whether a path lies inside a root, the root itself included.
	 *
	 * @param root the directory
	 * @param path the path, absolute when the root is
	 * @return whether the normalized path is the normalized root or lies below it
	 */
	public static boolean encloses(@NotNull Path root, @NotNull Path path) {
		return path.normalize().startsWith(root.normalize());
	}
}
