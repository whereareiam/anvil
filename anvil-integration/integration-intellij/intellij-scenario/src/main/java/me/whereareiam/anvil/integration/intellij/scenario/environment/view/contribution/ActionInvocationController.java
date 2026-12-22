package me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution;

import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.ui.ValidationInfo;

import java.util.Map;
import java.util.Objects;
import javax.swing.JComponent;

import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import org.jetbrains.annotations.Nullable;

/**
 * Native form generated from portable action inputs, retaining input until explicitly changed.
 */
final class ActionInvocationController {
	private final EnvironmentSession session;
	private final ActionDescriptor action;
	private final ActionInvocationForm form;
	private final ActionInvocationDialog dialog;
	private final ActionHistory history;
	private boolean submitting;

	ActionInvocationController(
			EnvironmentSession session,
			ActionDescriptor action,
			ActionInvocationForm form,
			ActionInvocationDialog dialog,
			ActionHistory history
	) {
		this.session = session;
		this.action = action;
		this.form = form;
		this.dialog = dialog;
		this.history = history;

		updateAvailability();
	}

	JComponent component() {
		return form.getComponent();
	}

	@Nullable ValidationInfo validate() {
		return form.validateInputs();
	}

	void submit() {
		if (submitting || !canInvoke()) return;

		ValidationInfo validation = validate();
		if (validation != null) {
			dialog.showError(validation.message);
			return;
		}

		Map<String, String> arguments = form.arguments();
		submitting = true;
		dialog.showError(null);
		updateAvailability();
		session.getCommands().invoke(action, arguments).whenComplete((result, failure) ->
				ApplicationManager.getApplication().invokeLater(
						() -> complete(arguments, result, failure), ModalityState.any()));
	}

	private void complete(Map<String, String> arguments, @Nullable ActionResult result, @Nullable Throwable failure) {
		if (dialog.isDisposed() || session.getIdeProject().isDisposed()) return;

		submitting = false;
		updateAvailability();
		if (failure != null) {
			dialog.showError(failure.getMessage());
			return;
		}

		Objects.requireNonNull(result, "A successful invocation must return an action result");
		form.showResult(result);
		if (result.successful()) history.remember(arguments);
	}

	private boolean canInvoke() {
		EnvironmentState state = session.getState();

		return state.isRunning()
				&& state.getSnapshot().sessionId() != null
				&& state.getSnapshot().actions()
					.stream()
					.anyMatch(current ->
							current.target().equals(action.target())
									&& current.definition().id().equals(action.definition().id())
									&& current.availability().enabled());
	}

	private void updateAvailability() {
		dialog.setInvocable(!submitting && canInvoke());
	}

	void close() {
		session.getDrafts().keep(action, form.draft());
	}
}
