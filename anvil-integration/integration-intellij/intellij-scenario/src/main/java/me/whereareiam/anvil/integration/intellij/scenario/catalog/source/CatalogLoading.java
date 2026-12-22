package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.model.SourceSnapshot;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import me.whereareiam.anvil.integration.intellij.scenario.settings.ScenarioSettings;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioSource;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

/**
 * Decides when the selected source's scenarios load, and loads them.
 * <p>
 * They load once for each source, when the user asks, and after an import that {@link ImportRefreshPolicy} accepts;
 * always only while nothing else uses the project.
 */
@RequiredArgsConstructor
final class CatalogLoading {
	private final @NotNull Project project;
	private final @NotNull DiscoveryProgress progress;
	private final @NotNull Set<String> attempted = new HashSet<>();
	private final @NotNull ImportRefreshPolicy importRefresh = new ImportRefreshPolicy(
			() -> ScenarioSettings.getInstance().getValues().isRefreshAfterSync());
	private boolean requested;

	/**
	 * Asks for the selected source's scenarios; they load with the next {@link #loadWhenReady()} that can.
	 */
	void request() {
		requested = true;
	}

	void cancelRequest() {
		requested = false;
	}

	void importSucceeded() {
		importRefresh.importSucceeded();
	}

	void importFailed() {
		importRefresh.importFailed();
	}

	/**
	 * Loads the source the user has just selected.
	 */
	void sourceSelected() {
		importRefresh.selectionChanged();
		request();
		loadWhenReady();
	}

	void preferencesChanged() {
		importRefresh.preferencesChanged(progress.getSnapshot().getSelectedSource());
		loadWhenReady();
	}

	/**
	 * Compares a completed detection with what the catalog has loaded.
	 */
	void sourcesDetected() {
		ScenarioCatalog.Snapshot loaded = catalog().snapshot();
		if (loaded.getSource() != null && loaded.getState() == ScenarioCatalog.State.READY)
			importRefresh.catalogLoaded(loaded.getSource());

		importRefresh.detected(progress.getSnapshot().getSelectedSource());
	}

	/**
	 * Loads the selected source unless that was tried before or its scenarios are already shown.
	 */
	void loadUnseen() {
		ScenarioSource selected = progress.getSnapshot().getSelectedSource();
		if (selected != null && !attempted.contains(selected.getId()) && !catalog().snapshot().isReadyFor(selected)) request();

		loadWhenReady();
	}

	/**
	 * Loads what was requested or is due after an import, once the project is free for it.
	 */
	void loadWhenReady() {
		ScenarioSource selected = progress.getSnapshot().getSelectedSource();
		if (selected == null || !ready()) return;
		if (!requested && !importRefresh.refreshDue(selected)) return;

		requested = false;
		importRefresh.loading(selected);
		attempted.add(selected.getId());
		progress.update(snapshot -> snapshot.toBuilder().syncFailure(null).failure(null).build());

		try {
			catalog().load(selected);
		} catch (IllegalStateException failure) {
			progress.update(snapshot -> snapshot.toBuilder().failure(failure.getMessage()).build());
		}

		progress.changed();
	}

	private boolean ready() {
		SourceSnapshot snapshot = progress.getSnapshot();

		return !progress.isClosed()
				&& snapshot.getState() == DiscoveryState.IDLE
				&& snapshot.getListing().getActiveSync() == null
				&& snapshot.getSyncFailure() == null
				&& TrustedProjects.isProjectTrusted(project)
				&& !EnvironmentLifecycle.getInstance(project).hasActiveSession()
				&& catalog().snapshot().getState() != ScenarioCatalog.State.LOADING;
	}

	private @NotNull ScenarioCatalog catalog() {
		return ScenarioCatalog.getInstance(project);
	}
}
