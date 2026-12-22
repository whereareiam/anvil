package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview;

import com.intellij.openapi.actionSystem.ActionToolbar;
import com.intellij.openapi.project.Project;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model.OverviewItem;
import me.whereareiam.anvil.integration.intellij.scenario.navigation.DefinitionNavigator;
import me.whereareiam.anvil.integration.intellij.scenario.navigation.WorkspaceNavigator;
import me.whereareiam.anvil.integration.intellij.scenario.window.component.details.DefinitionDetailsPanel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Connects an environment's process tree with the details of its selection; commands are registered actions.
 */
final class OverviewController {
	private final @NotNull EnvironmentSession session;
	private final @NotNull DefinitionNavigator definitions;
	private final @NotNull WorkspaceNavigator workspaces;
	private final @NotNull ProcessTree processes;
	private final @NotNull SelectionDetails selection;
	private final @NotNull DefinitionDetailsPanel details;
	private final @NotNull ActionToolbar toolbar;

	OverviewController(
			@NotNull Project project,
			@NotNull EnvironmentSession session,
			@NotNull OverviewPanel view,
			@NotNull ActionToolbar toolbar
	) {
		this.session = session;
		this.toolbar = toolbar;

		definitions = new DefinitionNavigator(project);
		workspaces = new WorkspaceNavigator(project);
		details = view.details;
		selection = new SelectionDetails(view.details, view.contributions);
		processes = new ProcessTree(view.tree, view.model, view.root, this::selectionChanged);
	}

	/**
	 * Returns the name of the selected process, or null when the scenario itself is selected.
	 */
	@Nullable String selectedProcessName() {
		OverviewItem.Process selected = processes.selected();

		return selected == null ? null : selected.process().getName();
	}

	void openDefinition(@NotNull String definition) {
		definitions.open(session.getSource(), definition, session, details::showNavigationStatus);
	}

	void openWorkspace(@NotNull String path) {
		workspaces.open(path, session, details::showNavigationStatus);
	}

	void update() {
		processes.show(shownState());
		selectionChanged();
	}

	private void selectionChanged() {
		selection.show(shownState(), processes.selected());
		toolbar.updateActionsAsync();
	}

	/**
	 * Leaves out contributed actions and observations, which show themselves, so their changes rebuild nothing here.
	 */
	private @NotNull EnvironmentState shownState() {
		EnvironmentState state = session.getState();

		return state.toBuilder()
				.snapshot(state.getSnapshot().toBuilder().actions(List.of()).observations(List.of()).build())
				.build();
	}
}
