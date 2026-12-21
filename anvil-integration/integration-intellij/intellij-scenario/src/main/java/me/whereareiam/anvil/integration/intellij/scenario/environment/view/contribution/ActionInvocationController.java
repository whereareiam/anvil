package me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution;

import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.ui.ValidationInfo;

import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.swing.JComponent;

import me.whereareiam.anvil.integration.intellij.scenario.console.CommandHistory;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionInput;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.api.type.action.ActionInputType;
import org.jetbrains.annotations.Nullable;

/**
 * Native form generated from portable action inputs, retaining input until explicitly changed.
 */
final class ActionInvocationController {
	private final EnvironmentSession session;
	private final Consumer<Boolean> availability;
	private final Consumer<String> errors;
	private final BooleanSupplier disposed;
	private final ActionDescriptor action;
	private final ActionInvocationForm form;
	private boolean submitting;

	ActionInvocationController(
			EnvironmentSession session,
			ActionDescriptor action,
			ActionInvocationForm form,
			Consumer<Boolean> availability,
			Consumer<String> errors,
			BooleanSupplier disposed
	) {
		this.session = session;
		this.action = action;
		this.form = form;
		this.availability = availability;
		this.errors = errors;
		this.disposed = disposed;

		updateAvailability();
	}

	JComponent component() {
		return form.getComponent();
	}

	private CommandHistory.Scope key(ActionInput input) {
		return CommandHistory.Scope.builder()
				.source(session.getSource().getId())
				.definition(session.getScenario().definition())
				.target(action.target().type() + ":" + action.target().name())
				.operation(action.definition().id() + ":" + input.name())
				.build();
	}

	@Nullable ValidationInfo validate() {
		return form.validateInputs();
	}

	void submit() {
		if (submitting || !canInvoke()) return;

		ValidationInfo validation = validate();
		if (validation != null) {
			errors.accept(validation.message);
			return;
		}

		Map<String, String> arguments = form.arguments();
		submitting = true;
		errors.accept(null);
		updateAvailability();
		session.getCommands().invoke(action, arguments).whenComplete((result, failure) ->
				ApplicationManager.getApplication().invokeLater(
						() -> complete(arguments, result, failure), ModalityState.any()));
	}

	private void complete(Map<String, String> arguments, @Nullable ActionResult result, @Nullable Throwable failure) {
		if (disposed.getAsBoolean() || session.getIdeProject().isDisposed()) return;

		submitting = false;
		updateAvailability();
		if (failure != null) {
			errors.accept(failure.getMessage());
			return;
		}

		Objects.requireNonNull(result, "A successful invocation must return an action result");
		form.showResult(result);
		if (result.successful()) remember(arguments);

	}

	private void remember(Map<String, String> arguments) {
		for (ActionInput input : action.definition().inputs()) {
			if (input.sensitive() || input.type() == ActionInputType.BOOLEAN
					|| input.type() == ActionInputType.CHOICE
					|| !arguments.containsKey(input.name())) {
				continue;
			}

			session.getIdeProject().getService(CommandHistory.class)
					.submitted(key(input), arguments.get(input.name()));
		}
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
		availability.accept(!submitting && canInvoke());
	}

	void close() {
		session.getDrafts().keep(action, form.draft());
	}
}
