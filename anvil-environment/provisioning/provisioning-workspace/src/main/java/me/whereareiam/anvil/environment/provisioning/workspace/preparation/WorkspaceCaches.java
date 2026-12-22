package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCache;
import me.whereareiam.anvil.api.workspace.type.CachePolicy;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.snapshot.WorkspaceSnapshotCache;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * The caches of one process workspace: restored from compatible snapshots at preparation and saved after a successful
 * run, each under the identity its declaration names.
 */
@RequiredArgsConstructor
final class WorkspaceCaches {
	private final @NotNull Path workspace;
	private final @NotNull List<WorkspaceCache> caches;
	private final @NotNull String snapshotIdentity;
	private final @NotNull String processIdentity;
	private final @NotNull WorkspaceSnapshotCache snapshots;
	private final @NotNull WorkspaceFiles files;

	/**
	 * Restores every cache whose policy restores it.
	 */
	void restore() {
		for (WorkspaceCache cache : caches)
			if (cache.policy() == CachePolicy.RESTORE_AND_SAVE
					|| cache.policy() == CachePolicy.RESTORE_ONLY)
				snapshots.restore(identity(cache), cache.effectiveKey(),
						files.resolveRelative(workspace, cache.path(), "Cache path"));
	}

	/**
	 * Saves every cache whose policy saves it.
	 */
	void save() {
		for (WorkspaceCache cache : caches)
			if (cache.policy() == CachePolicy.RESTORE_AND_SAVE || cache.policy() == CachePolicy.SAVE_ONLY)
				snapshots.save(identity(cache), cache.effectiveKey(),
						files.resolveRelative(workspace, cache.path(), "Cache path"));
	}

	private String identity(WorkspaceCache cache) {
		return switch (cache.identity()) {
			case PROCESS_AND_ASSETS -> snapshotIdentity;
			case PROCESS -> processIdentity;
		};
	}
}
