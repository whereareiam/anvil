package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.workspace.type.WorkspaceMode;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * A session's claim on its process workspace: a fresh workspace is recreated and owned outright, a persistent one is
 * owned while this claim holds its {@code .anvil.lock} file lock.
 */
@RequiredArgsConstructor
final class WorkspaceOwnership {
	private final @NotNull Path workspace;
	private final @NotNull WorkspaceMode mode;
	private final @NotNull WorkspaceFiles files;

	private @Nullable FileChannel lockChannel;
	/**
	 * Whether this claim took ownership of the workspace, which {@link #acquire(Path)} does once it succeeds.
	 */
	@Getter
	private boolean owned;

	/**
	 * Takes ownership of the workspace, recreating a fresh one below the root and locking a persistent one.
	 *
	 * @param root the configured workspace root
	 * @throws ProvisioningException when another holder uses the persistent workspace or it cannot be locked
	 */
	void acquire(@NotNull Path root) {
		if (mode == WorkspaceMode.FRESH) {
			owned = true;
			files.recreate(root, workspace);
			return;
		}

		try {
			Files.createDirectories(workspace);
			lockChannel = FileChannel.open(workspace.resolve(".anvil.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
			if (lockChannel.tryLock() == null) throw new ProvisioningException("Persistent workspace is already in use: " + workspace);
			owned = true;
		} catch (OverlappingFileLockException failure) {
			throw new ProvisioningException("Persistent workspace is already in use: " + workspace, failure);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not acquire workspace " + workspace, failure);
		}
	}

	/**
	 * Releases the persistent workspace's lock, if this claim holds it.
	 *
	 * @throws ProvisioningException when the lock cannot be released
	 */
	void release() {
		if (lockChannel == null) return;

		try {
			// Closing the owning channel releases its file lock as well.
			lockChannel.close();
		} catch (IOException failure) {
			throw new ProvisioningException("Could not release persistent workspace lock", failure);
		} finally {
			lockChannel = null;
		}
	}
}
