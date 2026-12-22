package me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution

import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor
import javax.swing.Action
import javax.swing.JComponent

/**
 * Action dialog presentation; invocation, history, and availability remain in Java.
 */
class ActionInvocationDialog(
	private val session: EnvironmentSession,
	private val action: ActionDescriptor
) : DialogWrapper(session.ideProject) {
	private val form: ActionInvocationForm
	private val controller: ActionInvocationController

	init {
		val history = ActionHistory(session, action)
		form = ActionInvocationForm(
			action,
			"${ContributionsPanel.kind(action.target())}: ${action.target().name()}",
			session.drafts.of(action),
			history.entries(),
			history.limit()
		)
		controller = ActionInvocationController(
			session,
			action,
			form,
			this,
			history
		)
		title = ContributionsPanel.label(action.definition())
		setOKButtonText("Run")
		setCancelButtonText("Close")
		init()
	}

	public override fun createCenterPanel(): JComponent = controller.component()
	public override fun doValidate(): ValidationInfo? = controller.validate()
	public override fun doOKAction() = controller.submit()
	override fun dispose() {
		controller.close()
		super.dispose()
	}

	fun setInvocable(invocable: Boolean) {
		isOKActionEnabled = invocable
	}

	fun showError(message: String?) = setErrorText(message)
}
