package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution.ContributionsPanel;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model.OverviewItem;
import me.whereareiam.anvil.integration.intellij.scenario.window.component.details.DefinitionDetailsPanel;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import me.whereareiam.anvil.tooling.api.type.action.ActionTargetType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Shows what is known about the overview's selection, and the actions and values contributed to it.
 */
@RequiredArgsConstructor
final class SelectionDetails {
	private final @NotNull DefinitionDetailsPanel details;
	private final @NotNull ContributionsPanel contributions;
	private @Nullable String shownProcess;
	private @Nullable ScenarioDescriptor shownScenario;
	private @Nullable SessionSnapshot shownSnapshot;

	/**
	 * Shows one process, or the scenario when none is selected.
	 */
	void show(@NotNull EnvironmentState state, @Nullable OverviewItem.Process selected) {
		String process = selected == null ? null : selected.process().getName();
		if (!Objects.equals(process, shownProcess)
				|| !state.getScenario().equals(shownScenario)
				|| !state.getSnapshot().equals(shownSnapshot)) {
			shownProcess = process;
			shownScenario = state.getScenario();
			shownSnapshot = state.getSnapshot();
			showDetails(state, selected);
		}

		showContributions(state.getScenario(), process);
	}

	private void showDetails(@NotNull EnvironmentState state, @Nullable OverviewItem.Process selected) {
		if (selected == null) {
			details.showEnvironment(state.getScenario(), state.getSnapshot(), state.getStatus());
			return;
		}

		var session = state.getSnapshot().state();
		var definition = selected.process().getDefinition();
		var live = selected.process().getLive();
		if (definition != null) details.showProcess(state.getScenario(), definition, live, session);
		if (definition == null && live != null) details.showRuntimeProcess(live, session);
	}

	private void showContributions(@NotNull ScenarioDescriptor scenario, @Nullable String process) {
		ActionTarget scenarioTarget = target(ActionTargetType.SCENARIO, scenario.name());
		if (process == null) {
			contributions.update(scenarioTarget);
			return;
		}

		contributions.update(target(ActionTargetType.PROCESS, process), scenarioTarget);
	}

	private static @NotNull ActionTarget target(@NotNull ActionTargetType type, @NotNull String name) {
		return ActionTarget.builder().type(type).name(name).build();
	}
}
