package me.whereareiam.anvil.integration.intellij.scenario.action.catalog;

import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * One reason an action on the project is unavailable, and when it holds.
 */
@RequiredArgsConstructor
final class Refusal {
	private final @NotNull Predicate<Project> applies;
	private final @NotNull String reason;

	/**
	 * Returns why the action is unavailable now, or null when nothing speaks against it.
	 *
	 * @param refusals an action's reasons, the one to show first in front
	 */
	static @Nullable String first(@NotNull List<Refusal> refusals, @NotNull Project project) {
		for (Refusal refusal : refusals)
			if (refusal.applies.test(project)) return refusal.reason;

		return null;
	}
}
