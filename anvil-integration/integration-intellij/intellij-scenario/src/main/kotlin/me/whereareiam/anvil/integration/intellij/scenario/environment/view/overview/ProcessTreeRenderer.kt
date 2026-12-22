package me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview

import com.intellij.icons.AllIcons
import com.intellij.ui.ColoredTreeCellRenderer
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.overview.model.OverviewItem
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation
import me.whereareiam.anvil.integration.intellij.scenario.window.component.status.StatusIcon
import me.whereareiam.anvil.integration.intellij.scenario.window.component.status.StatusPresentation
import javax.swing.JTree
import javax.swing.tree.DefaultMutableTreeNode

/**
 * Renders the environment process tree and its live status overlays.
 */
class ProcessTreeRenderer : ColoredTreeCellRenderer() {
	override fun customizeCellRenderer(tree: JTree, value: Any, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, focus: Boolean) {
		val item = (value as DefaultMutableTreeNode).userObject
		toolTipText = null
		when (item) {
			is OverviewItem.Process -> renderProcess(item)
			is OverviewItem.Scenario -> {
				append(item.name())
				icon = StatusIcon.overlay(
					StatusPresentation.environmentTone(item.status()),
					StatusPresentation.environmentLabel(item.status()),
					ScenarioPresentation.scenarioIcon()
				)
				toolTipText = item.description()
			}
		}
		accessibleContext?.accessibleDescription = toolTipText
	}

	private fun renderProcess(item: OverviewItem.Process) {
		val reported = item.process().live?.state()
		val label = StatusPresentation.processLabel(reported, item.session())
		append(item.process().displayName)
		icon = StatusIcon.overlay(StatusPresentation.processTone(reported, item.session()), label,
			item.process().definition?.let { ScenarioPresentation.processIcon(it) } ?: AllIcons.RunConfigurations.Application
		)
		toolTipText = "${item.process().displayName} · ${StatusPresentation.processDescription(reported, item.session())}"
	}
}
