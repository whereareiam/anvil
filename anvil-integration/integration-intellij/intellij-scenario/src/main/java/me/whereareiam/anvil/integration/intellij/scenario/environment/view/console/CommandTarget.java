package me.whereareiam.anvil.integration.intellij.scenario.environment.view.console;

import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.console.model.ProcessChoice;
import me.whereareiam.anvil.integration.intellij.scenario.window.component.status.StatusPresentation;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;

/**
 * The console's command line: the process a command goes to, and sending it while that process is ready.
 */
final class CommandTarget {
	private static final ProcessChoice SELECT_TARGET = new ProcessChoice(null, "Select target", null);

	private final @NotNull EnvironmentSession session;
	private final @NotNull JComboBox<ProcessChoice> targets;
	private final @NotNull CommandInput command;
	private final @NotNull JButton send;
	private @NotNull List<ProcessChoice> choices = List.of();
	private boolean updating;

	CommandTarget(
			@NotNull EnvironmentSession session,
			@NotNull JComboBox<ProcessChoice> targets,
			@NotNull CommandInput command,
			@NotNull JButton send
	) {
		this.session = session;
		this.targets = targets;
		this.command = command;
		this.send = send;

		targets.addItem(SELECT_TARGET);
		targets.setPrototypeDisplayValue(SELECT_TARGET);
		targets.addActionListener(event -> {
			if (!updating) update();
		});
		send.addActionListener(event -> send());
		command.onSubmit(this::send);
	}

	/**
	 * Replaces the processes, keeping the selected one while it is still there.
	 */
	void show(@NotNull List<ProcessChoice> choices) {
		String previous = selected().getName();
		this.choices = choices;
		updating = true;
		try {
			targets.removeAllItems();
			targets.addItem(SELECT_TARGET);
			choices.forEach(targets::addItem);
			targets.setSelectedItem(ProcessChoice.of(previous, choices, SELECT_TARGET));
		} finally {
			updating = false;
		}

		update();
	}

	/**
	 * Selects the process the next command goes to, or none.
	 */
	void select(@Nullable String process) {
		targets.setSelectedItem(ProcessChoice.of(process, choices, SELECT_TARGET));
	}

	/**
	 * Offers sending only while the selected process takes commands.
	 */
	void update() {
		EnvironmentState state = session.getState();
		ProcessChoice selected = selected();
		String process = selected.getName();
		command.scope(process, "console");

		boolean available = process != null && state.isReady(process);
		command.setEnabled(available);
		send.setEnabled(available);
		command.getEmptyText().setText(process == null ? "Choose a command target" : "Console command");
		targets.setToolTipText(process == null
				? "Choose one process to receive the command"
				: selected.getDisplayName() + " · " + description(state, process));
	}

	private static @NotNull String description(@NotNull EnvironmentState state, @NotNull String process) {
		ProcessSnapshot live = state.process(process);

		return StatusPresentation.processDescription(live == null ? null : live.state(), state.getSnapshot().state());
	}

	private @NotNull ProcessChoice selected() {
		ProcessChoice selected = (ProcessChoice) targets.getSelectedItem();

		return selected == null ? SELECT_TARGET : selected;
	}

	private void send() {
		update();
		if (send.isEnabled() && !command.getText().isBlank()) command.submit();
	}
}
