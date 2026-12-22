package me.whereareiam.anvil.integration.intellij.scenario.catalog.view.tree;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation;
import me.whereareiam.anvil.tooling.api.model.process.ProcessDefinition;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.tree.DefaultMutableTreeNode;

/**
 * A row of the scenario tree, which knows the scenario and the process that selecting it means.
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public abstract sealed class CatalogNode extends DefaultMutableTreeNode {
	private final @NotNull ScenarioDescriptor scenario;

	/**
	 * Returns what stays the same about this row when the catalog is loaded again.
	 */
	public abstract @NotNull String getIdentity();

	/**
	 * Returns the row's text, by which typing in the tree finds it.
	 */
	public abstract @NotNull String getLabel();

	/**
	 * Returns the process this row stands for, or null for a scenario of several.
	 */
	public abstract @Nullable ProcessDefinition getProcess();

	@Override
	public String toString() {
		return getLabel();
	}

	/**
	 * A scenario, which stands for its process as well when it has only one.
	 */
	public static final class ScenarioNode extends CatalogNode {
		ScenarioNode(@NotNull ScenarioDescriptor scenario) {
			super(scenario);
		}

		@Override
		public @NotNull String getIdentity() {
			return ScenarioPresentation.identity(getScenario());
		}

		@Override
		public @NotNull String getLabel() {
			return getScenario().displayName();
		}

		@Override
		public @Nullable ProcessDefinition getProcess() {
			return ScenarioPresentation.standaloneProcess(getScenario());
		}
	}

	/**
	 * One server or proxy below its scenario.
	 */
	@Getter
	public static final class ProcessNode extends CatalogNode {
		private final @NotNull ProcessDefinition process;

		ProcessNode(@NotNull ScenarioDescriptor scenario, @NotNull ProcessDefinition process) {
			super(scenario);
			this.process = process;
		}

		@Override
		public @NotNull String getIdentity() {
			return ScenarioPresentation.identity(getScenario()) + "/" + process.name();
		}

		@Override
		public @NotNull String getLabel() {
			return process.displayName();
		}
	}
}
