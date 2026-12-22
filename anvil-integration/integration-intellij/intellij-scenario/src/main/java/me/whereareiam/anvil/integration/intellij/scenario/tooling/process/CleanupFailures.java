package me.whereareiam.anvil.integration.intellij.scenario.tooling.process;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The rule the tooling processes finish by: each step runs even when an earlier one failed, the first failure is
 * reported with the later ones suppressed on it, and work that fails is undone before its failure is thrown.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CleanupFailures {
	/**
	 * Runs one step.
	 *
	 * @param step the step to run
	 * @param first the first failure of the earlier steps, or {@code null} when none failed
	 * @return the first failure, which is the step's own when no earlier step failed
	 */
	static @Nullable Throwable attempt(@NotNull Step step, @Nullable Throwable first) {
		try {
			step.run();

			return first;
		} catch (Throwable failure) {
			if (failure instanceof InterruptedException) Thread.currentThread().interrupt();

			return add(first, failure);
		}
	}

	/**
	 * Adds a failure to the first one.
	 *
	 * @param first the first failure, or {@code null} when none was seen
	 * @param failure the failure just seen
	 * @return the first failure, with the new one suppressed on it unless it is the same failure
	 */
	static @NotNull Throwable add(@Nullable Throwable first, @NotNull Throwable failure) {
		if (first == null) return failure;
		if (first != failure) first.addSuppressed(failure);

		return first;
	}

	/**
	 * Runs work and, when it fails, undoes what it began: the work's failure is thrown with the undo's suppressed on
	 * it.
	 *
	 * @param undo undoes the work, given its failure
	 * @param work the work to run
	 */
	static void undoing(@NotNull Consumer<Throwable> undo, @NotNull Runnable work) {
		try {
			work.run();
		} catch (RuntimeException | Error failure) {
			attempt(() -> undo.accept(failure), failure);
			throw failure;
		}
	}

	/**
	 * A step, which may fail with a checked exception of its own.
	 */
	@FunctionalInterface
	interface Step {
		/**
		 * Runs the step.
		 *
		 * @throws Exception when the step fails
		 */
		void run() throws Exception;
	}
}
