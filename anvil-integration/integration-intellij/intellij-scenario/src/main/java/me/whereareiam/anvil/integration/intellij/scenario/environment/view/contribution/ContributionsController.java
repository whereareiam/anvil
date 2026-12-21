package me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution;

import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import com.intellij.ui.components.JBLabel;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;

import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Filters contributed actions and observations for the selected runtime targets.
 */
final class ContributionsController {
	private final @NotNull EnvironmentSession session;
	private final @NotNull ContributionsPanel view;
	private final @NotNull JComboBox<ActionDescriptor> actions;
	private final @NotNull JButton invoke;
	private final @NotNull JBLabel availability;
	private final @NotNull DefaultListModel<ObservationDescriptor> observations;

	private List<ActionDescriptor> shownActions = List.of();
	private List<ObservationDescriptor> shownObservations = List.of();
	private boolean contributionsVisible;
	private boolean actionControlsVisible;

	ContributionsController(
			@NotNull EnvironmentSession session,
			@NotNull ContributionsPanel view
	) {
		this.session = session;
		this.view = view;

		actions = view.actions;
		invoke = view.invoke;
		availability = view.availability;
		observations = view.observations;
		actions.addActionListener(event -> updateAvailability());
		invoke.addActionListener(event -> {
			ActionDescriptor selected = (ActionDescriptor) actions.getSelectedItem();
			if (selected != null && invoke.isEnabled()) new ActionInvocationDialog(session, selected).show();
		});
	}

	public void update(@Nullable ActionTarget target, ActionTarget... additional) {
		Set<ActionTarget> targets = new HashSet<>(Arrays.asList(additional));
		if (target != null) targets.add(target);

		EnvironmentState state = session.getState();
		SessionSnapshot snapshot = state.getSnapshot();
		view.setMultipleScopes(targets.size() > 1);
		List<ActionDescriptor> currentActions =
				snapshot.actions().stream()
						.filter(action -> targets.contains(action.target()))
						.toList();
		List<ObservationDescriptor> currentObservations =
				snapshot.observations().stream()
						.filter(value -> targets.contains(value.target()))
						.toList();

		updateActions(currentActions);
		updateObservations(currentObservations);
		updateVisibility(!currentActions.isEmpty() || !currentObservations.isEmpty(), !currentActions.isEmpty());
		updateAvailability(state);
	}

	private void updateVisibility(boolean contributionsVisible, boolean actionControlsVisible) {
		if (this.contributionsVisible != contributionsVisible) {
			this.contributionsVisible = contributionsVisible;
			view.setVisible(contributionsVisible);
		}
		if (this.actionControlsVisible != actionControlsVisible) {
			this.actionControlsVisible = actionControlsVisible;
			view.setActionsVisible(actionControlsVisible);
		}
	}

	private void updateActions(@NotNull List<ActionDescriptor> current) {
		if (shownActions.equals(current)) return;

		ActionDescriptor previous = (ActionDescriptor) actions.getSelectedItem();
		shownActions = current;
		actions.setModel(new DefaultComboBoxModel<>(current.toArray(ActionDescriptor[]::new)));
		if (previous == null) return;

		ActionDescriptor replacement = current.stream()
				.filter(action -> sameAction(action, previous))
				.findFirst()
				.orElseGet(() -> current.stream()
						.filter(action -> sameDefinition(action, previous))
						.findFirst()
						.orElse(null));

		if (replacement != null) actions.setSelectedItem(replacement);
	}

	private void updateObservations(@NotNull List<ObservationDescriptor> current) {
		if (shownObservations.equals(current)) return;

		shownObservations = current;
		observations.clear();
		current.forEach(observations::addElement);
	}

	private static boolean sameAction(
			@NotNull ActionDescriptor first,
			@NotNull ActionDescriptor second
	) {
		return first.target().equals(second.target()) && sameDefinition(first, second);
	}

	private static boolean sameDefinition(
			@NotNull ActionDescriptor first,
			@NotNull ActionDescriptor second
	) {
		return first.definition().id().equals(second.definition().id());
	}

	private void updateAvailability() {
		updateAvailability(session.getState());
	}

	private void updateAvailability(@NotNull EnvironmentState state) {
		ActionDescriptor action = (ActionDescriptor) actions.getSelectedItem();
		boolean active = state.isRunning() && state.getSnapshot().sessionId() != null;

		invoke.setEnabled(active && action != null && action.availability().enabled());
		String reason = action == null || action.availability().enabled()
				? ""
				: action.availability().reason();

		availability.setText(
				!active ? "Environment is not running" : reason == null ? "Action unavailable" : reason);
	}

}
