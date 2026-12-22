package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview;

import com.intellij.ui.treeStructure.Tree;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model.OverviewItem;
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation;
import me.whereareiam.anvil.integration.intellij.scenario.window.component.status.StatusPresentation;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

/**
 * Fills the overview's tree with the scenario and its processes, keeping the selection and expansion when they change.
 */
final class ProcessTree {
	private final @NotNull Tree tree;
	private final @NotNull DefaultTreeModel model;
	private final @NotNull DefaultMutableTreeNode root;
	private @Nullable ScenarioDescriptor shownScenario;
	private @Nullable SessionSnapshot shownSnapshot;
	private boolean expanded = true;
	private boolean updating;

	ProcessTree(
			@NotNull Tree tree,
			@NotNull DefaultTreeModel model,
			@NotNull DefaultMutableTreeNode root,
			@NotNull Runnable selectionChanged
	) {
		this.tree = tree;
		this.model = model;
		this.root = root;

		tree.setCellRenderer(new ProcessTreeRenderer());
		tree.addTreeSelectionListener(event -> selectionChanged.run());
		tree.addTreeExpansionListener(new ExpansionListener());
	}

	/**
	 * Returns the selected process, or null when the scenario itself is selected.
	 */
	@Nullable OverviewItem.Process selected() {
		Object selected = tree.getLastSelectedPathComponent();
		if (!(selected instanceof DefaultMutableTreeNode node)) return null;

		return node.getUserObject() instanceof OverviewItem.Process process ? process : null;
	}

	/**
	 * Rebuilds the rows when the scenario or its reported processes have changed.
	 */
	void show(@NotNull EnvironmentState state) {
		if (state.getScenario().equals(shownScenario) && state.getSnapshot().equals(shownSnapshot)) return;

		shownScenario = state.getScenario();
		shownSnapshot = state.getSnapshot();
		updating = true;
		try {
			OverviewItem.Process previous = selected();
			fill(state);
			model.reload();
			restoreSelection(previous);
			restoreExpansion();
		} finally {
			updating = false;
		}
	}

	private void fill(@NotNull EnvironmentState state) {
		Map<String, OverviewItem.Process> processes = processes(state);
		root.removeAllChildren();
		if (processes.size() == 1 && ScenarioPresentation.standaloneProcess(state.getScenario()) != null) {
			root.setUserObject(processes.values().iterator().next());
			return;
		}

		root.setUserObject(new OverviewItem.Scenario(
				state.getScenario().displayName(),
				state.getStatus(),
				StatusPresentation.environmentDescription(state.getScenario(), state.getSnapshot(), state.getStatus())));
		for (OverviewItem.Process process : processes.values()) root.add(new DefaultMutableTreeNode(process));
	}

	private static @NotNull Map<String, OverviewItem.Process> processes(@NotNull EnvironmentState state) {
		Map<String, OverviewItem.Process> processes = new LinkedHashMap<>();
		for (var process : ScenarioPresentation.processes(state.getScenario(), state.getSnapshot())) {
			processes.put(process.getName(), new OverviewItem.Process(
					process.getName(),
					process.getDisplayName(),
					process.getDefinition(),
					process.getLive(),
					state.getSnapshot().state()));
		}

		return processes;
	}

	private void restoreSelection(@Nullable OverviewItem.Process previous) {
		DefaultMutableTreeNode row = previous == null ? null : row(previous.name());
		tree.setSelectionPath(new TreePath((row == null ? root : row).getPath()));
	}

	private @Nullable DefaultMutableTreeNode row(@NotNull String process) {
		for (int index = 0; index < root.getChildCount(); index++) {
			DefaultMutableTreeNode node = (DefaultMutableTreeNode) root.getChildAt(index);
			if (node.getUserObject() instanceof OverviewItem.Process item && item.name().equals(process)) return node;
		}

		return null;
	}

	private void restoreExpansion() {
		TreePath path = new TreePath(root.getPath());
		if (expanded) tree.expandPath(path);
		else tree.collapsePath(path);
	}

	private void remember(@NotNull TreeExpansionEvent event, boolean expanded) {
		if (updating || event.getPath().getLastPathComponent() != root) return;
		if (root.getUserObject() instanceof OverviewItem.Scenario) this.expanded = expanded;
	}

	private final class ExpansionListener implements TreeExpansionListener {
		@Override
		public void treeExpanded(TreeExpansionEvent event) {
			remember(event, true);
		}

		@Override
		public void treeCollapsed(TreeExpansionEvent event) {
			remember(event, false);
		}
	}
}
