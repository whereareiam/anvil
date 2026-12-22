package me.whereareiam.anvil.integration.intellij.scenario.catalog.view;

import com.intellij.build.BuildContentManager;
import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.SourceDiscovery;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.model.SourceSnapshot;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.type.source.SourceListingStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Chooses what takes the place of the scenarios while there are none to show, and what the user can do about it.
 */
@RequiredArgsConstructor
final class CatalogMessage {
	private final @NotNull Project project;
	private final @NotNull CatalogPanel view;
	private final @NotNull SourceDiscovery discovery;
	private final @NotNull ScenarioCatalog catalog;

	/**
	 * Shows the scenarios, or the message for why there are none.
	 *
	 * @param empty whether the selected source has no scenarios to list
	 * @param loaded the selected source's catalog, or null before it was first loaded
	 */
	void show(boolean empty, @Nullable ScenarioCatalog.Snapshot loaded) {
		var state = discovery.snapshot();
		if (!TrustedProjects.isProjectTrusted(project)) {
			view.showMessage("Project is in Safe Mode", "Trust this project to load its Anvil scenarios.", null, null);
			return;
		}

		if (state.getState() == DiscoveryState.SYNCING) {
			view.showMessage("Syncing project", "Scenarios load after the project import finishes.", null, null);
			return;
		}

		if (state.getSyncFailure() != null) {
			view.showMessage("Project sync needs attention", state.getSyncFailure().getMessage(), "View Sync Details",
					this::showSyncDetails);
			view.showSecondaryAction("Retry Sync", discovery::sync);
			return;
		}

		if (state.getFailure() != null) {
			view.showMessage("Anvil needs your attention", state.getFailure(), "Load Scenarios", discovery::refresh);
			return;
		}

		if (state.getState() == DiscoveryState.DETECTING && empty) {
			view.showMessage("Finding Anvil projects", "Reading the imported project.", null, null);
			return;
		}

		if (state.getSelectedSource() == null) {
			showMissingSource(state);
			return;
		}

		if (!empty) {
			view.showCatalog();
			return;
		}

		showCatalogState(loaded);
	}

	private void showMissingSource(@NotNull SourceSnapshot state) {
		boolean imported = state.getListing().getStatus() != SourceListingStatus.NOT_IMPORTED;
		view.showMessage(imported ? "Set up Anvil" : "Sync to discover scenarios", state.getListing().getMessage(),
				state.isCanSync() ? "Sync Project" : "Check Again", state.isCanSync() ? discovery::sync : discovery::refresh);
	}

	private void showCatalogState(@Nullable ScenarioCatalog.Snapshot loaded) {
		if (loaded != null && loaded.getFailure() != null) {
			view.showMessage("Could not load scenarios", loaded.getFailure(), "Show Output", this::showPreparationOutput);
			view.showSecondaryAction("Try Again", discovery::refresh);
			return;
		}

		if (loaded != null && loaded.getState() == ScenarioCatalog.State.LOADING) {
			view.showMessage("Loading scenarios", "Compiling the project and reading its scenario definitions.",
					"Show Output", this::showPreparationOutput);
			return;
		}

		boolean ready = loaded != null && loaded.getState() == ScenarioCatalog.State.READY;
		view.showMessage("No scenarios",
				ready ? "Add a class that implements AnvilScenarioDefinition, then load the scenarios again."
						: "Load this source's scenarios to see their servers and proxies.",
				"Load Scenarios", discovery::refresh);
	}

	private void showPreparationOutput() {
		CatalogDialogs.showPreparationOutput(project, catalog.getLog(), catalog::cancel);
	}

	private void showSyncDetails() {
		var failure = discovery.snapshot().getSyncFailure();
		if (failure == null) return;

		CatalogDialogs.showSyncDetails(project, failure.getDetails(),
				() -> BuildContentManager.getInstance(project).getOrCreateToolWindow().activate(null));
	}
}
