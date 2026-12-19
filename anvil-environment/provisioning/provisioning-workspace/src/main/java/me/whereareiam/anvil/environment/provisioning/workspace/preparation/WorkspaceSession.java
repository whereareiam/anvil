package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.model.process.MinecraftProcess;
import me.whereareiam.anvil.api.model.workspace.AssetSource;
import me.whereareiam.anvil.api.model.workspace.WorkspaceAsset;
import me.whereareiam.anvil.api.model.workspace.WorkspaceCache;
import me.whereareiam.anvil.api.model.workspace.WorkspaceCleanup;
import me.whereareiam.anvil.api.model.workspace.WorkspacePlan;
import me.whereareiam.anvil.api.type.AssetInstallMode;
import me.whereareiam.anvil.api.type.CachePolicy;
import me.whereareiam.anvil.api.type.CleanupPhase;
import me.whereareiam.anvil.api.type.WorkspaceMode;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.AssetRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.snapshot.WorkspaceSnapshotCache;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Owns a process workspace and its persistent lock from preparation through finalization.
 * Cache storage and filesystem operations are collaborators within the workspace boundary.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkspaceSession implements PreparedWorkspace {
	private final Path workspace;
	private final WorkspacePlan plan;
	private final String snapshotIdentity;
	private final String processIdentity;
	private final UnaryOperator<String> text;
	private final WorkspaceFiles files;
	private final WorkspaceSnapshotCache snapshots;

	private @Nullable FileChannel lockChannel;
	private boolean ownsWorkspace;
	private boolean started;
	private boolean finalized;

	/**
	 * Validates the workspace plan, acquires ownership, restores caches, and installs assets.
	 * Failed preparation finalizes only resources acquired by this attempt.
	 *
	 * @param workspaceRoot configured workspace root
	 * @param workspace process workspace directory
	 * @param declared declared assets, caches, and cleanup
	 * @param providerDefaults provider-contributed cache defaults
	 * @param process process declaration used to select compatible snapshots
	 * @param text fills in the text of text assets before they are written
	 * @param snapshots borrowed workspace snapshot storage
	 * @param files confined workspace operations
	 * @return prepared workspace session
	 */
	public static @NotNull PreparedWorkspace prepare(
			@NotNull Path workspaceRoot,
			@NotNull Path workspace,
			@NotNull WorkspacePlan declared,
			@NotNull List<WorkspaceCache> providerDefaults,
			@NotNull MinecraftProcess process,
			@NotNull UnaryOperator<String> text,
			@NotNull WorkspaceSnapshotCache snapshots,
			@NotNull WorkspaceFiles files
	) {
		WorkspacePlan plan = new WorkspacePlanValidator(files).validate(declared, providerDefaults);
		Path root = workspaceRoot.toAbsolutePath().normalize();
		Path directory = files.resolveDirectory(root, workspace);

		WorkspaceSession session = new WorkspaceSession(
				directory,
				plan,
				snapshots.identity(process, plan.assets()),
				snapshots.identity(process),
				text,
				files,
				snapshots
		);

		try {
			session.acquire(root);
			session.install();

			return session;
		} catch (RuntimeException | Error failure) {
			session.rollback(failure);
			throw failure;
		}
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
		List<WorkspaceAsset> assets = current(refresh);
		if (!started) {
			started = true;
			return;
		}

		installAssets(assets);
	}

	/**
	 * Returns the plan's assets, each with the source the refresh names for its target.
	 */
	private List<WorkspaceAsset> current(WorkspaceRefresh refresh) {
		Map<Path, AssetSource> sources = new LinkedHashMap<>();
		for (AssetRefresh asset : refresh.assets()) {
			Path target = files.resolveRelative(workspace, asset.target(), "Asset target");
			if (sources.put(target, asset.source()) != null)
				throw new IllegalArgumentException("The refresh names the asset target " + asset.target() + " twice");
		}

		List<WorkspaceAsset> assets = new ArrayList<>();
		for (WorkspaceAsset planned : plan.assets()) {
			AssetSource source = sources.remove(files.resolveRelative(workspace, planned.target(), "Asset target"));
			assets.add(source == null ? planned : planned.toBuilder().source(source).build());
		}
		if (!sources.isEmpty())
			throw new IllegalArgumentException("The workspace's plan has no asset at " + sources.keySet() + ": " + workspace);

		return new WorkspacePlanValidator(files).validate(WorkspacePlan.builder().assets(assets).build(), List.of())
				.assets();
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

		Failures failures = new Failures();
		if (ownsWorkspace) finishOwned(successful, failures);
		failures.attempt(this::release);
		failures.throwFirst();
	}

	/**
	 * Saves a successful run's caches and deletes the cleanups that apply: those after every stop, and those on
	 * failure when the run or an earlier step of finishing failed.
	 */
	private void finishOwned(boolean successful, Failures failures) {
		if (successful) failures.attempt(this::saveCaches);
		for (WorkspaceCleanup cleanup : plan.cleanups()) {
			boolean applies = cleanup.phase() == CleanupPhase.AFTER_STOP
					|| ((!successful || failures.any()) && cleanup.phase() == CleanupPhase.ON_FAILURE);
			if (applies) failures.attempt(() -> files.delete(workspace, cleanup.path()));
		}
	}

	/**
	 * Finalizes a directly used session as successful.
	 */
	@Override
	public void close() {
		finish(true);
	}

	private void acquire(Path root) {
		if (plan.mode() == WorkspaceMode.FRESH) {
			ownsWorkspace = true;
			files.recreate(root, workspace);
			return;
		}

		try {
			Files.createDirectories(workspace);
			lockChannel = FileChannel.open(workspace.resolve(".anvil.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
			if (lockChannel.tryLock() == null) throw new ProvisioningException("Persistent workspace is already in use: " + workspace);
			ownsWorkspace = true;
		} catch (OverlappingFileLockException failure) {
			throw new ProvisioningException("Persistent workspace is already in use: " + workspace, failure);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not acquire workspace " + workspace, failure);
		}
	}

	private void saveCaches() {
		for (WorkspaceCache cache : plan.caches())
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

	private void install() {
		for (WorkspaceCleanup cleanup : plan.cleanups())
			if (cleanup.phase() == CleanupPhase.BEFORE_START)
				files.delete(workspace, cleanup.path());

		for (WorkspaceCache cache : plan.caches())
			if (cache.policy() == CachePolicy.RESTORE_AND_SAVE
					|| cache.policy() == CachePolicy.RESTORE_ONLY)
				snapshots.restore(identity(cache), cache.effectiveKey(),
						files.resolveRelative(workspace, cache.path(), "Cache path"));

		installAssets(plan.assets());
	}

	private void installAssets(List<WorkspaceAsset> assets) {
		for (WorkspaceAsset asset : assets) {
			Path target = files.resolveRelative(workspace, asset.target(), "Asset target");
			if (asset.mode() == AssetInstallMode.SEED_ONCE && Files.exists(target)) continue;
			AssetSource source = asset.source();
			if (source.isText()) {
				files.write(text.apply(source.text()), workspace, asset.target());
				continue;
			}

			Path sourcePath = source.path();
			if (sourcePath == null) throw new ProvisioningException("Workspace asset source must be resolved to a local path: " + source);
			if (asset.mode() == AssetInstallMode.ALWAYS && Files.isDirectory(sourcePath))
				files.deleteAbsolute(target);
			files.copy(sourcePath, workspace, asset.target());
		}
	}

	private void release() {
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

	private void rollback(Throwable failure) {
		try {
			finish(false);
		} catch (RuntimeException | Error cleanup) {
			if (cleanup != failure) failure.addSuppressed(cleanup);
		}
	}

	/**
	 * The failures of finishing, which attempts every step: the first is thrown with the later ones suppressed on it.
	 */
	private static final class Failures {
		private final List<Throwable> failures = new ArrayList<>();

		void attempt(Runnable action) {
			try {
				action.run();
			} catch (RuntimeException | Error failure) {
				failures.add(failure);
			}
		}

		boolean any() {
			return !failures.isEmpty();
		}

		void throwFirst() {
			if (failures.isEmpty()) return;

			Throwable first = failures.getFirst();
			for (Throwable failure : failures.subList(1, failures.size()))
				if (failure != first) first.addSuppressed(failure);

			if (first instanceof Error error) throw error;
			throw (RuntimeException) first;
		}
	}
}
