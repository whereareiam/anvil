package me.whereareiam.anvil.integration.intellij.scenario.environment;

import com.intellij.util.concurrency.annotations.RequiresEdt;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Values entered for contributed actions and not sent yet, kept for as long as their session is open.
 */
public final class ActionDrafts {
	private final @NotNull Map<Scope, Map<String, String>> drafts = new HashMap<>();
	private volatile boolean closed;

	/**
	 * Returns the values kept for one action and target, empty when there are none.
	 */
	@RequiresEdt
	public @NotNull Map<String, String> of(@NotNull ActionDescriptor action) {
		return drafts.getOrDefault(Scope.of(action), Map.of());
	}

	/**
	 * Keeps the entered values of an action's inputs, except those of sensitive ones.
	 */
	@RequiresEdt
	public void keep(@NotNull ActionDescriptor action, @NotNull Map<String, String> values) {
		if (closed) return;

		Map<String, String> safe = new HashMap<>();
		action.definition().inputs().forEach(input -> {
			if (!input.sensitive() && values.containsKey(input.name()))
				safe.put(input.name(), values.get(input.name()));
		});
		drafts.put(Scope.of(action), Map.copyOf(safe));
	}

	void close() {
		closed = true;
		drafts.clear();
	}

	private record Scope(@NotNull String id, @NotNull ActionTarget target) {
		private static @NotNull Scope of(@NotNull ActionDescriptor action) {
			return new Scope(action.definition().id(), action.target());
		}
	}
}
