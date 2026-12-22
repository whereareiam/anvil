package me.whereareiam.anvil.integration.intellij.scenario.catalog.view.tree;

import com.intellij.ui.treeStructure.Tree;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

/**
 * Retains user expansion choices independently from catalog refreshes and search filtering.
 */
public final class ScenarioTreeExpansion {
	private final Map<String, Boolean> choices = new HashMap<>();
	private boolean automatic;
	private boolean restoring;

	boolean setAutomatic(boolean automatic) {
		if (this.automatic == automatic) return false;
		this.automatic = automatic;
		choices.clear();

		return true;
	}

	void remember(@NotNull TreeExpansionEvent event, boolean expanded) {
		if (restoring) return;
		if (event.getPath().getLastPathComponent() instanceof CatalogNode node) choices.put(node.getIdentity(), expanded);
	}

	void retain(@NotNull Set<String> identities) {
		choices.keySet().retainAll(identities);
	}

	void restore(@NotNull Tree tree, @NotNull DefaultMutableTreeNode root) {
		restoring = true;

		try {
			for (int index = 0; index < root.getChildCount(); index++) {
				CatalogNode node = (CatalogNode) root.getChildAt(index);
				TreePath path = new TreePath(node.getPath());
				if (choices.getOrDefault(node.getIdentity(), automatic)) {
					tree.expandPath(path);
					continue;
				}
				tree.collapsePath(path);
			}
		} finally {
			restoring = false;
		}
	}
}
