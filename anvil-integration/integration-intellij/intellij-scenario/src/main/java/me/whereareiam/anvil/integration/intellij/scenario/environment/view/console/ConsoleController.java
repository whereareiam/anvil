package me.whereareiam.anvil.integration.intellij.scenario.environment.view.console;

import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.scenario.console.ConsolePresentation;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.view.console.model.ProcessChoice;
import me.whereareiam.anvil.integration.intellij.scenario.window.ScenarioPresentation;
import me.whereareiam.anvil.tooling.api.model.process.ProcessSnapshot;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Connects the console's output list, its command line, and the native console they belong to.
 * <p>
 * Selecting a process in the output list also makes it the target of the next command.
 */
final class ConsoleController {
	private final @NotNull EnvironmentSession session;
	@Getter
	private final @NotNull ConsolePresentation presentation;
	private final @NotNull OutputSources sources;
	private final @NotNull CommandTarget target;
	private @NotNull List<ProcessChoice> shownChoices = List.of();
	private @NotNull Map<String, ProcessSnapshot> liveProcesses = Map.of();

	ConsoleController(@NotNull EnvironmentSession session, @NotNull ConsolePanel view) {
		this.session = session;
		presentation = new ConsolePresentation(session.getIdeProject(), session.getLog(), session::stop, session);
		target = new CommandTarget(session, view.target, view.command, view.send);
		sources = new OutputSources(view.sources, view.sourceModel, presentation, target::select);
		view.sources.setCellRenderer(new ConsoleProcessRenderer(session, () -> liveProcesses));

		update();
	}

	void update() {
		EnvironmentState state = session.getState();
		liveProcesses = liveProcesses(state);
		List<ProcessChoice> choices = choices(state);
		if (!choices.equals(shownChoices)) {
			shownChoices = choices;
			sources.show(choices);
			target.show(choices);
		}

		sources.repaint();
		target.update();
	}

	private static @NotNull List<ProcessChoice> choices(@NotNull EnvironmentState state) {
		return ScenarioPresentation.processes(state.getScenario(), state.getSnapshot()).stream()
				.map(process -> new ProcessChoice(
						process.getName(),
						process.getDisplayName(),
						process.getDefinition() == null ? null : process.getDefinition().role()))
				.toList();
	}

	private static @NotNull Map<String, ProcessSnapshot> liveProcesses(@NotNull EnvironmentState state) {
		Map<String, ProcessSnapshot> live = new LinkedHashMap<>();
		for (ProcessSnapshot process : state.getSnapshot().processes()) live.put(process.name(), process);

		return Map.copyOf(live);
	}
}
