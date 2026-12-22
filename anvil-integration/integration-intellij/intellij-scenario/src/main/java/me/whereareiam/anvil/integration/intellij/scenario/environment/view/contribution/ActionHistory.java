package me.whereareiam.anvil.integration.intellij.scenario.environment.view.contribution;

import me.whereareiam.anvil.integration.intellij.scenario.console.CommandHistory;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionInput;
import me.whereareiam.anvil.tooling.api.type.action.ActionInputType;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the user entered before for one action on one target, input by input. Sensitive inputs are never kept.
 */
final class ActionHistory {
	private final @NotNull EnvironmentSession session;
	private final @NotNull ActionDescriptor action;
	private final @NotNull CommandHistory commands;

	ActionHistory(@NotNull EnvironmentSession session, @NotNull ActionDescriptor action) {
		this.session = session;
		this.action = action;

		commands = CommandHistory.getInstance(session.getIdeProject());
	}

	/**
	 * Returns how many entries an input keeps; zero disables history.
	 */
	int limit() {
		return commands.limit();
	}

	/**
	 * Returns the earlier entries by input name, most recent first.
	 */
	@NotNull Map<String, List<String>> entries() {
		Map<String, List<String>> entries = new LinkedHashMap<>();
		for (ActionInput input : action.definition().inputs())
			if (!input.sensitive()) entries.put(input.name(), commands.history(scope(input)));

		return entries;
	}

	/**
	 * Keeps the typed inputs of a successful invocation; there is nothing to recall for a checkbox or a choice.
	 */
	void remember(@NotNull Map<String, String> arguments) {
		for (ActionInput input : action.definition().inputs()) {
			boolean typed = input.type() != ActionInputType.BOOLEAN && input.type() != ActionInputType.CHOICE;
			if (input.sensitive() || !typed || !arguments.containsKey(input.name())) continue;

			commands.submitted(scope(input), arguments.get(input.name()));
		}
	}

	private @NotNull CommandHistory.Scope scope(@NotNull ActionInput input) {
		return CommandHistory.Scope.builder()
				.source(session.getSource().getId())
				.definition(session.getScenario().definition())
				.target(action.target().type() + ":" + action.target().name())
				.operation(action.definition().id() + ":" + input.name())
				.build();
	}
}
