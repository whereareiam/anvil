package me.whereareiam.anvil.integration.intellij.scenario.environment.view.players;

import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.DefaultListModel;

import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution.ContributionsPanel;
import me.whereareiam.anvil.tooling.api.model.PlayerDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import me.whereareiam.anvil.tooling.api.type.action.ActionTargetType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Retains observed players and coordinates the selected player controls.
 */
final class PlayersController {
	private final @NotNull EnvironmentSession session;
	private final @NotNull Map<String, PlayerDescriptor> retainedPlayers = new LinkedHashMap<>();
	private final @NotNull DefaultListModel<PlayerDescriptor> model;
	private final @NotNull JBList<PlayerDescriptor> players;
	private final @NotNull JBLabel title;
	private final @NotNull JBLabel info;
	private final @NotNull ContributionsPanel contributions;

	private @NotNull List<PlayerDescriptor> displayedPlayers = List.of();
	private boolean updatingList;

	PlayersController(
			@NotNull EnvironmentSession session,
			@NotNull PlayersPanel view
	) {
		this.session = session;

		model = view.model;
		players = view.players;
		title = view.title;
		info = view.info;
		contributions = view.contributions;

		players.setCellRenderer(new PlayerRenderer(player -> status(player, session.getState())));
		players.addListSelectionListener(event -> {
			if (!updatingList) updateControls(session.getState());
		});
	}

	void update() {
		EnvironmentState state = session.getState();
		retainedPlayers.putAll(index(state.getSnapshot().players()));
		List<PlayerDescriptor> current = List.copyOf(retainedPlayers.values());

		if (!current.equals(displayedPlayers)) refreshList(current);
		players.repaint();
		updateControls(state);
	}

	private static @NotNull Map<String, PlayerDescriptor> index(
			@NotNull List<PlayerDescriptor> players
	) {
		Map<String, PlayerDescriptor> indexed = new LinkedHashMap<>();
		for (PlayerDescriptor player : players) indexed.put(player.name(), player);

		return indexed;
	}

	private void refreshList(@NotNull List<PlayerDescriptor> current) {
		PlayerDescriptor previous = players.getSelectedValue();
		displayedPlayers = current;
		updatingList = true;

		try {
			model.clear();
			current.forEach(model::addElement);
			restoreSelection(previous);
		} finally {
			updatingList = false;
		}
	}

	private void restoreSelection(@Nullable PlayerDescriptor previous) {
		if (previous != null && retainedPlayers.containsKey(previous.name())) {
			players.setSelectedValue(retainedPlayers.get(previous.name()), true);
			return;
		}

		if (!model.isEmpty()) players.setSelectedIndex(0);
	}

	private void updateControls(@NotNull EnvironmentState state) {
		PlayerDescriptor selected = players.getSelectedValue();
		updateContributions(selected);
		title.setText(selected == null ? "No player selected" : selected.displayName());
		info.setText(selected == null
				? "Players appear when the scenario creates them."
				: status(selected, state).getLabel());
	}

	private void updateContributions(@Nullable PlayerDescriptor selected) {
		if (selected == null) {
			contributions.update(null);
			return;
		}

		contributions.update(target(selected.name()));
	}

	private static @NotNull ActionTarget target(@NotNull String player) {
		return ActionTarget.builder().type(ActionTargetType.PLAYER).name(player).build();
	}

	private @NotNull PlayerStatus status(
			@NotNull PlayerDescriptor player,
			@NotNull EnvironmentState state
	) {
		if (!state.isActive()) return PlayerStatus.COMPLETED;
		if (state.getSnapshot().players().stream().noneMatch(present -> present.name().equals(player.name())))
			return PlayerStatus.LEFT;

		return PlayerStatus.PRESENT;
	}
}
