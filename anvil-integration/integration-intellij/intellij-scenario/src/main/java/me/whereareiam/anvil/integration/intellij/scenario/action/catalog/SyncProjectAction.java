package me.whereareiam.anvil.integration.intellij.scenario.action.catalog;

import com.intellij.icons.AllIcons;
import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.SourceDiscovery;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Re-imports the linked build so new or renamed scenario sources are discovered.
 */
public final class SyncProjectAction extends DumbAwareAction {
	private static final List<Refusal> REFUSALS = List.of(
			new Refusal(project -> !TrustedProjects.isProjectTrusted(project), "Trust the project to sync it"),
			new Refusal(project -> !SourceDiscovery.getInstance(project).snapshot().isCanSync(), "No linked build to sync"),
			new Refusal(project -> SourceDiscovery.getInstance(project).snapshot().getState() != DiscoveryState.IDLE,
					"The project is being inspected"),
			new Refusal(project -> EnvironmentLifecycle.getInstance(project).hasActiveSession(), "Stop the running environment first"));

	@Override
	public @NotNull ActionUpdateThread getActionUpdateThread() {
		return ActionUpdateThread.BGT;
	}

	@Override
	public void update(@NotNull AnActionEvent event) {
		var presentation = event.getPresentation();
		presentation.setIcon(AllIcons.Actions.SyncPanels);
		Project project = event.getProject();
		String refusal = project == null ? "No project" : Refusal.first(REFUSALS, project);
		presentation.setEnabled(refusal == null);
		presentation.setDescription(refusal == null ? "Import the build again and discover its scenario sources" : refusal);
	}

	@Override
	public void actionPerformed(@NotNull AnActionEvent event) {
		Project project = event.getProject();
		if (project != null && Refusal.first(REFUSALS, project) == null) SourceDiscovery.getInstance(project).sync();
	}
}
