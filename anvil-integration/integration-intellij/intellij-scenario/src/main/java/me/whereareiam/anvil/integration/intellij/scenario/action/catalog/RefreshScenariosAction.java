package me.whereareiam.anvil.integration.intellij.scenario.action.catalog;

import com.intellij.icons.AllIcons;
import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.SourceDiscovery;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Prepares the selected source again and reloads its scenarios.
 */
public final class RefreshScenariosAction extends DumbAwareAction {
	private static final List<Refusal> REFUSALS = List.of(
			new Refusal(project -> !TrustedProjects.isProjectTrusted(project), "Trust the project to load its scenarios"),
			new Refusal(project -> EnvironmentLifecycle.getInstance(project).hasActiveSession(), "Stop the running environment first"),
			new Refusal(project -> SourceDiscovery.getInstance(project).snapshot().getState() != DiscoveryState.IDLE,
					"Wait until the project has been inspected"),
			new Refusal(project -> ScenarioCatalog.getInstance(project).snapshot().getState() == ScenarioCatalog.State.LOADING,
					"The scenarios are loading"));

	@Override
	public @NotNull ActionUpdateThread getActionUpdateThread() {
		return ActionUpdateThread.BGT;
	}

	@Override
	public void update(@NotNull AnActionEvent event) {
		var presentation = event.getPresentation();
		presentation.setIcon(AllIcons.Actions.Refresh);
		Project project = event.getProject();
		if (project == null) {
			presentation.setEnabled(false);
			return;
		}

		var catalog = ScenarioCatalog.getInstance(project).snapshot();
		var source = SourceDiscovery.getInstance(project).snapshot().getSelectedSource();
		presentation.setText(source != null && catalog.isReadyFor(source) ? "Reload Scenarios" : "Load Scenarios");
		String refusal = Refusal.first(REFUSALS, project);
		presentation.setEnabled(refusal == null);
		presentation.setDescription(refusal == null ? "Compile the project and read its scenario definitions" : refusal);
	}

	@Override
	public void actionPerformed(@NotNull AnActionEvent event) {
		Project project = event.getProject();
		if (project != null && Refusal.first(REFUSALS, project) == null) SourceDiscovery.getInstance(project).refresh();
	}
}
