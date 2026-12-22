package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.exception.ProjectSyncException;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.model.SourceSnapshot;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import me.whereareiam.anvil.integration.intellij.source.BuildIntegrations;
import me.whereareiam.anvil.integration.intellij.type.source.SourceListingStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * Syncs the project through its build integration, or follows a sync that is already running.
 */
@RequiredArgsConstructor
final class ProjectSync {
	private final @NotNull Project project;
	private final @NotNull DiscoveryProgress progress;
	private final @NotNull CatalogLoading loading;
	private final @NotNull Runnable ended;
	private @Nullable CompletableFuture<Void> observed;
	private boolean started;

	/**
	 * Reports whether the project can be synced now.
	 */
	boolean isPossible() {
		SourceSnapshot snapshot = progress.getSnapshot();

		return !progress.isClosed()
				&& TrustedProjects.isProjectTrusted(project)
				&& snapshot.isCanSync()
				&& snapshot.getState() != DiscoveryState.SYNCING
				&& !EnvironmentLifecycle.getInstance(project).hasActiveSession();
	}

	/**
	 * Reports whether the detected project calls for a sync without being asked: one is running, or the project was
	 * never imported and no sync was tried yet.
	 */
	boolean isDue() {
		SourceSnapshot snapshot = progress.getSnapshot();
		if (snapshot.getSyncFailure() != null || !isPossible()) return false;

		return snapshot.getListing().getActiveSync() != null
				|| !started && snapshot.getListing().getStatus() == SourceListingStatus.NOT_IMPORTED;
	}

	/**
	 * Follows the given sync, or starts one when there is none.
	 */
	void start(@Nullable CompletableFuture<Void> running) {
		started = true;
		progress.update(snapshot -> snapshot.toBuilder()
				.state(DiscoveryState.SYNCING)
				.syncFailure(null)
				.failure(null)
				.build());
		progress.changed();

		try {
			CompletableFuture<Void> operation = running == null ? project.getService(BuildIntegrations.class).sync() : running;
			operation.whenComplete((ignored, failure) -> progress.onEventThread(() -> completed(failure)));
		} catch (RuntimeException failure) {
			progress.update(snapshot -> snapshot.toBuilder().state(DiscoveryState.IDLE).build());
			failed(failure);
			progress.changed();
		}
	}

	/**
	 * Waits for the import the latest detection found running, unless a sync of its own reports the outcome.
	 */
	void observeImport() {
		CompletableFuture<Void> operation = progress.getSnapshot().getListing().getActiveSync();
		if (observed == operation) return;

		observed = operation;
		if (operation == null) return;

		operation.whenComplete((ignored, failure) -> progress.onEventThread(() -> {
			if (observed == operation && progress.getSnapshot().getState() != DiscoveryState.SYNCING) report(failure);
		}));
	}

	private void completed(@Nullable Throwable failure) {
		progress.update(snapshot -> snapshot.toBuilder().state(DiscoveryState.IDLE).build());
		report(failure);
	}

	private void report(@Nullable Throwable failure) {
		if (failure == null) loading.importSucceeded();
		else failed(failure);

		ended.run();
	}

	private void failed(@NotNull Throwable failure) {
		progress.update(snapshot -> snapshot.toBuilder().syncFailure(ProjectSyncException.from(failure)).build());
		loading.cancelRequest();
		loading.importFailed();
	}
}
