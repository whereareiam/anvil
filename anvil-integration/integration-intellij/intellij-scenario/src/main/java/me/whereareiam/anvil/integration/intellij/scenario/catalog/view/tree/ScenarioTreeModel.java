package me.whereareiam.anvil.integration.intellij.scenario.catalog.view.tree;

import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation;
import me.whereareiam.anvil.tooling.api.model.process.ProcessDefinition;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

/**
 * Projects scenario descriptors into {@link CatalogNode}s and restores stable selections.
 */
public final class ScenarioTreeModel {
	@Getter(AccessLevel.PACKAGE)
	private final @NotNull DefaultMutableTreeNode root = new DefaultMutableTreeNode("Scenarios");
	@Getter(AccessLevel.PACKAGE)
	private final @NotNull DefaultTreeModel model = new DefaultTreeModel(root);

	void rebuild(@NotNull List<ScenarioDescriptor> scenarios, @NotNull String search) {
		root.removeAllChildren();
		String query = search.strip().toLowerCase(Locale.ROOT);
		for (ScenarioDescriptor scenario : scenarios) {
			if (!matches(scenario, query)) continue;

			var parent = new CatalogNode.ScenarioNode(scenario);
			if (ScenarioPresentation.standaloneProcess(scenario) == null) {
				for (ProcessDefinition process : scenario.processes())
					parent.add(new CatalogNode.ProcessNode(scenario, process));
			}

			root.add(parent);
		}

		model.reload();
	}

	@Nullable TreePath pathFor(@Nullable String identity) {
		if (identity == null) return null;

		var nodes = root.depthFirstEnumeration();
		while (nodes.hasMoreElements()) {
			if (nodes.nextElement() instanceof CatalogNode node && identity.equals(node.getIdentity())) return new TreePath(node.getPath());
		}

		return null;
	}

	static boolean matches(@NotNull ScenarioDescriptor scenario, @NotNull String query) {
		if (query.isBlank()) return true;

		StringBuilder text = new StringBuilder(scenario.displayName())
				.append(' ')
				.append(scenario.name());

		if (scenario.description() != null) text.append(' ').append(scenario.description());
		if (scenario.category() != null) text.append(' ').append(scenario.category().name());

		text.append(' ').append(String.join(" ", scenario.tags()));
		for (ProcessDefinition process : scenario.processes()) {
			text.append(' ')
					.append(process.displayName())
					.append(' ')
					.append(process.platform());
		}

		return text.toString()
				.toLowerCase(Locale.ROOT)
				.contains(query);
	}
}
