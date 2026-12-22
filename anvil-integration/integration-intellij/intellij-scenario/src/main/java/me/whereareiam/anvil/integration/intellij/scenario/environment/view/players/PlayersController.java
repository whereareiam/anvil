package me.whereareiam.anvil.integration.intellij.scenario.environment.view.players;

import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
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
	private final @NotNull PlayersPanel view;
	private final @NotNull Map<String, PlayerDescriptor> retainedPlayers = new LinkedHashMap<>();

	private @NotNull List<PlayerDescriptor> displayedPlayers = List.of();
	private boolean updatingList;

	PlayersController(
			@NotNull EnvironmentSession session,
			@NotNull PlayersPanel view
	) {
		this.session = session;
		this.view = view;


		view.players.setCellRenderer(new PlayerRenderer(player -> status(player, session.getState())));
		view.players.addListSelectionListener(event -> {
			if (!updatingList) updateControls(session.getState());
		});
	}

	void update() {
		EnvironmentState state = session.getState();
		retainedPlayers.putAll(index(state.getSnapshot().players()));
		List<PlayerDescriptor> current = List.copyOf(retainedPlayers.values());

		if (!current.equals(displayedPlayers)) refreshList(current);
		view.players.repaint();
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
		PlayerDescriptor previous = view.players.getSelectedValue();
		displayedPlayers = current;
		updatingList = true;

		try {
			view.model.clear();
			current.forEach(view.model::addElement);
			restoreSelection(previous);
		} finally {
			updatingList = false;
		}
	}

	private void restoreSelection(@Nullable PlayerDescriptor previous) {
		if (previous != null && retainedPlayers.containsKey(previous.name())) {
			view.players.setSelectedValue(retainedPlayers.get(previous.name()), true);
			return;
		}

		if (!view.model.isEmpty()) view.players.setSelectedIndex(0);
	}

	private void updateControls(@NotNull EnvironmentState state) {
		PlayerDescriptor selected = view.players.getSelectedValue();
		updateContributions(selected);
		view.title.setText(selected == null ? "No player selected" : selected.displayName());
		view.info.setText(selected == null
				? "Players appear when the scenario creates them."
				: status(selected, state).getLabel());
	}

	private void updateContributions(@Nullable PlayerDescriptor selected) {
		if (selected == null) {
			view.contributions.update(null);
			return;
		}

		view.contributions.update(target(selected.name()));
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
