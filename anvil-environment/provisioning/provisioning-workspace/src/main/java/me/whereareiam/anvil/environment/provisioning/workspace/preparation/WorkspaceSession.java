package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCleanup;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.api.workspace.type.CleanupPhase;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.snapshot.WorkspaceSnapshotCache;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/**
 * Owns a process workspace from preparation through finalization: its ownership, caches and assets, and the cleanups
 * its plan declares.
 */
public final class WorkspaceSession implements PreparedWorkspace {
	private final Path workspace;
	private final WorkspacePlan plan;
	private final WorkspaceFiles files;
	private final WorkspaceOwnership ownership;
	private final WorkspaceCaches caches;
	private final WorkspaceAssets assets;

	private boolean started;
	private boolean finalized;

	private WorkspaceSession(
			@NotNull Path workspace,
			@NotNull WorkspacePlan plan,
			@NotNull WorkspaceRequest request,
			@NotNull WorkspaceSnapshotCache snapshots,
			@NotNull WorkspaceFiles files
	) {
		this.workspace = workspace;
		this.plan = plan;
		this.files = files;
		ownership = new WorkspaceOwnership(workspace, plan.mode(), files);
		caches = new WorkspaceCaches(workspace, plan.caches(), snapshots.identity(request.process(), plan.assets()),
				snapshots.identity(request.process()), snapshots, files);
		assets = new WorkspaceAssets(workspace, plan.assets(), request.text(), files);
	}

	/**
	 * Validates the workspace plan, acquires ownership, restores caches, and installs assets.
	 * Failed preparation finalizes only resources acquired by this attempt.
	 *
	 * @param request the workspace root and directory, the declared plan, the provider's cache defaults, the process
	 * whose compatible snapshots are used and the filling of text assets
	 * @param snapshots borrowed workspace snapshot storage
	 * @param files confined workspace operations
	 * @return prepared workspace session
	 */
	public static @NotNull PreparedWorkspace prepare(
			@NotNull WorkspaceRequest request,
			@NotNull WorkspaceSnapshotCache snapshots,
			@NotNull WorkspaceFiles files
	) {
		WorkspacePlan plan = new WorkspacePlanValidator(files).validate(request.plan(), request.providerDefaults());
		Path root = request.root().toAbsolutePath().normalize();
		Path directory = files.resolveDirectory(root, request.directory());

		WorkspaceSession session = new WorkspaceSession(directory, plan, request, snapshots, files);
		CleanupFailures.undoing(() -> session.finish(false), () -> {
			session.ownership.acquire(root);
			session.install();
		});

		return session;
	}

	/**
	 * Returns the absolute process workspace path.
	 *
	 * @return workspace path
	 */
	@Override
	public @NotNull Path workspace() {
		return workspace;
	}

	/**
	 * Installs the assets again from their current sources before every generation but the first, which preparation
	 * already installed for.
	 */
	@Override
	public synchronized void refresh(@NotNull WorkspaceRefresh refresh) {
		if (finalized) throw new IllegalStateException("Workspace is finalized: " + workspace);
		List<WorkspaceAsset> current = assets.current(refresh);
		if (!started) {
			started = true;
			return;
		}

		assets.install(current);
	}

	/**
	 * Saves successful caches, performs applicable cleanup, and releases workspace ownership.
	 * Every cleanup is attempted and secondary failures are suppressed on the first failure.
	 *
	 * @param successful whether the scenario completed normally
	 */
	@Override
	public synchronized void finish(boolean successful) {
		if (finalized) return;
		finalized = true;

		Throwable failure = ownership.owned() ? finishOwned(successful) : null;
		failure = CleanupFailures.attempt(ownership::release, failure);
		CleanupFailures.rethrow(failure);
	}

	/**
	 * Saves a successful run's caches and deletes the cleanups that apply: those after every stop, and those on
	 * failure when the run or an earlier step of finishing failed.
	 *
	 * @return the first failure of these steps, or {@code null} when all completed
	 */
	private @Nullable Throwable finishOwned(boolean successful) {
		Throwable failure = successful ? CleanupFailures.attempt(caches::save, null) : null;
		for (WorkspaceCleanup cleanup : plan.cleanups()) {
			boolean applies = cleanup.phase() == CleanupPhase.AFTER_STOP
					|| ((!successful || failure != null) && cleanup.phase() == CleanupPhase.ON_FAILURE);
			if (applies) failure = CleanupFailures.attempt(() -> files.delete(workspace, cleanup.path()), failure);
		}

		return failure;
	}

	/**
	 * Finalizes a directly used session as successful.
	 */
	@Override
	public void close() {
		finish(true);
	}

	private void install() {
		for (WorkspaceCleanup cleanup : plan.cleanups())
			if (cleanup.phase() == CleanupPhase.BEFORE_START)
				files.delete(workspace, cleanup.path());

		caches.restore();
		assets.install();
	}
}
