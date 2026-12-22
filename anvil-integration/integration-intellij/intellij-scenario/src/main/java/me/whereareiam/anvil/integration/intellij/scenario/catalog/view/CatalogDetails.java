package me.whereareiam.anvil.integration.intellij.scenario.catalog.view;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.SourceDiscovery;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.navigation.DefinitionNavigator;
import me.whereareiam.anvil.integration.intellij.scenario.navigation.WorkspaceNavigator;
import me.whereareiam.anvil.tooling.api.model.process.ProcessDefinition;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Shows the details of the catalog's selection, live while its environment runs, and opens the links in them.
 */
final class CatalogDetails implements Disposable {
	private final @NotNull CatalogPanel view;
	private final @NotNull SourceDiscovery discovery;
	private final @NotNull DefinitionNavigator definitions;
	private final @NotNull WorkspaceNavigator workspaces;
	private @Nullable EnvironmentSession execution;
	private @Nullable Disposable executionSubscription;
	private boolean disposed;

	CatalogDetails(@NotNull Project project, @NotNull CatalogPanel view, @NotNull SourceDiscovery discovery) {
		this.view = view;
		this.discovery = discovery;

		definitions = new DefinitionNavigator(project);
		workspaces = new WorkspaceNavigator(project);
	}

	/**
	 * Follows the active environment of the selected source, for the tree's live overlay and the details.
	 */
	void follow(@Nullable EnvironmentSession session) {
		ScenarioSource source = discovery.snapshot().getSelectedSource();
		EnvironmentSession next = session != null && session.isActive() && source != null
				&& session.getSource().getId().equals(source.getId()) ? session : null;
		if (execution != next) {
			if (executionSubscription != null) Disposer.dispose(executionSubscription);
			executionSubscription = null;
			execution = next;
			if (next != null) {
				executionSubscription = Disposer.newDisposable("Anvil catalog execution");
				Disposer.register(this, executionSubscription);
				next.subscribe(this::executionChanged, executionSubscription);
			}
		}

		executionChanged();
	}

	private void executionChanged() {
		if (disposed) return;
		if (execution != null && !execution.isActive()) {
			follow(null);
			return;
		}

		EnvironmentState state = execution == null ? null : execution.getState();
		view.showExecution(
				state == null ? null : state.getScenario(),
				state == null ? null : state.getSnapshot(),
				state == null ? null : state.getStatus());
		selectionChanged();
	}

	/**
	 * Shows what is known about the selected scenario or process, live while its environment runs.
	 */
	void selectionChanged() {
		if (disposed) return;

		view.updateActions();
		ScenarioDescriptor selected = view.selectedScenario();
		if (selected == null) {
			view.details.empty();
			return;
		}

		ProcessDefinition process = view.selectedProcess();
		ScenarioSource source = discovery.snapshot().getSelectedSource();
		if (execution == null || !execution.isActive() || source == null || !execution.runs(source, selected)) {
			showDeclaration(selected, process);
			return;
		}

		EnvironmentState state = execution.getState();
		ScenarioDescriptor scenario = state.getScenario();
		var snapshot = state.getSnapshot();
		if (process == null) {
			view.details.showEnvironment(scenario, snapshot, state.getStatus());
			return;
		}

		var current = scenario.processes().stream()
				.filter(candidate -> candidate.name().equals(process.name()))
				.findFirst()
				.orElse(null);
		if (current == null) {
			showDeclaration(selected, process);
			return;
		}

		view.details.showProcess(scenario, current, state.process(current.name()), snapshot.state());
	}

	private void showDeclaration(@NotNull ScenarioDescriptor scenario, @Nullable ProcessDefinition process) {
		if (process == null) {
			view.details.showScenario(scenario);
			return;
		}

		view.details.showProcess(scenario, process, null, SessionState.IDLE);
	}

	void openDefinition(@NotNull String definition) {
		ScenarioSource source = discovery.snapshot().getSelectedSource();
		if (!disposed && source != null) definitions.open(source, definition, this, view.details::showNavigationStatus);
	}

	void openWorkspace(@NotNull String workspace) {
		if (!disposed) workspaces.open(workspace, this, view.details::showNavigationStatus);
	}

	@Override
	public void dispose() {
		disposed = true;
		if (executionSubscription != null) Disposer.dispose(executionSubscription);

		executionSubscription = null;
		execution = null;
	}
}
