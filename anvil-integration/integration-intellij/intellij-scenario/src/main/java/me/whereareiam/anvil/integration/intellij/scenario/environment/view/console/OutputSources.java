package me.whereareiam.anvil.integration.intellij.scenario.environment.view.console;

import com.intellij.ui.components.JBList;
import me.whereareiam.anvil.integration.intellij.scenario.console.ConsolePresentation;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.console.model.ProcessChoice;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.DefaultListModel;

/**
 * The list of processes whose output the console can show; the selected one filters it.
 */
final class OutputSources {
	private static final ProcessChoice ALL_PROCESSES = new ProcessChoice(null, "All processes", null);

	private final @NotNull JBList<ProcessChoice> list;
	private final @NotNull DefaultListModel<ProcessChoice> model;
	private final @NotNull ConsolePresentation presentation;
	private @Nullable String shownProcess;
	private boolean updating;

	/**
	 * Fills the list with its entry for every process.
	 *
	 * @param chosen receives the process the user selects, or null for all of them
	 */
	OutputSources(
			@NotNull JBList<ProcessChoice> list,
			@NotNull DefaultListModel<ProcessChoice> model,
			@NotNull ConsolePresentation presentation,
			@NotNull Consumer<@Nullable String> chosen
	) {
		this.list = list;
		this.model = model;
		this.presentation = presentation;

		model.addElement(ALL_PROCESSES);
		list.setSelectedIndex(0);
		list.addListSelectionListener(event -> {
			if (updating || event.getValueIsAdjusting()) return;

			filter();
			chosen.accept(shownProcess);
		});
	}

	/**
	 * Replaces the processes, keeping the selected one while it is still there.
	 */
	void show(@NotNull List<ProcessChoice> choices) {
		updating = true;
		try {
			model.clear();
			model.addElement(ALL_PROCESSES);
			choices.forEach(model::addElement);
			list.setSelectedValue(ProcessChoice.of(shownProcess, choices, ALL_PROCESSES), false);
		} finally {
			updating = false;
		}

		filter();
	}

	void repaint() {
		list.repaint();
	}

	private void filter() {
		ProcessChoice selected = list.getSelectedValue();
		String process = selected == null ? null : selected.getName();
		if (Objects.equals(process, shownProcess)) return;

		shownProcess = process;
		presentation.setProcessFilter(process);
	}
}
