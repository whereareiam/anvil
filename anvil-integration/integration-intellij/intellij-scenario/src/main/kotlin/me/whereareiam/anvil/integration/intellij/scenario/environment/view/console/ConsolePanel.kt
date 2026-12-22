package me.whereareiam.anvil.integration.intellij.scenario.environment.view.console

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.ui.components.JBList
import com.intellij.util.ui.JBUI
import me.whereareiam.anvil.integration.intellij.scenario.console.ConsoleActions
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.console.model.ProcessChoice
import me.whereareiam.anvil.integration.intellij.scenario.window.component.ToolWindowPanel
import me.whereareiam.anvil.integration.intellij.scenario.window.component.ToolWindowScrollPane
import me.whereareiam.anvil.integration.intellij.scenario.window.component.ToolWindowSplitter
import java.awt.BorderLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.ListSelectionModel
import javax.swing.ScrollPaneConstants
import javax.swing.UIManager

/**
 * Console page of an environment tab: output source list, console toolbar, native console, and command input.
 * [OutputSources] filters what is shown, [CommandTarget] sends commands, and [ConsoleController] connects them.
 */
class ConsolePanel(session: EnvironmentSession) : ToolWindowPanel(BorderLayout()) {
	@JvmField internal val sourceModel = DefaultListModel<ProcessChoice>()
	@JvmField internal val sources: JBList<ProcessChoice> = SourceList(sourceModel).apply {
		selectionMode = ListSelectionModel.SINGLE_SELECTION
		accessibleContext.accessibleName = "Console output sources"
	}
	@JvmField internal val target = JComboBox<ProcessChoice>().apply {
		accessibleContext.accessibleName = "Command target"
	}
	@JvmField internal val command = CommandInput(session, "Console command").apply {
		accessibleContext.accessibleName = "Console command"
	}
	@JvmField internal val send = JButton("Send").apply {
		toolTipText = "Send console command to the selected target"
	}
	private val controller = ConsoleController(session, this)

	init {
		val input = ToolWindowPanel(BorderLayout(8, 0)).apply {
			border = JBUI.Borders.empty(8, 12)
			add(target, BorderLayout.WEST)
			add(command, BorderLayout.CENTER)
			add(send, BorderLayout.EAST)
		}
		val toolbar = ActionManager.getInstance().createActionToolbar("Anvil.Console", ConsoleActions.create(controller.presentation), false)
		val editor = ToolWindowPanel(BorderLayout()).apply {
			toolbar.targetComponent = controller.presentation.console.component
			add(toolbar.component, BorderLayout.WEST)
			add(controller.presentation.console.component, BorderLayout.CENTER)
			add(input, BorderLayout.SOUTH)
		}
		add(ToolWindowSplitter(
			"Anvil.Console.Processes",
			0.2f,
			ToolWindowScrollPane(sources).apply { horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER },
			editor
		), BorderLayout.CENTER)
	}

	fun presentation() = controller.presentation
	fun update() = controller.update()

	private class SourceList(model: DefaultListModel<ProcessChoice>) : JBList<ProcessChoice>(model) {
		override fun getScrollableTracksViewportWidth() = true
		override fun updateUI() {
			super.updateUI()
			background = JBUI.CurrentTheme.ToolWindow.background()
			border = UIManager.getBorder("Tree.border")
			fixedCellHeight = UIManager.getInt("Tree.rowHeight").takeIf { it > 0 } ?: -1
		}
	}
}
