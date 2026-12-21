package me.whereareiam.anvil.runner.session;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The rule a runner session gives up a scenario by: work that fails finishes the scenario it acquired, and the
 * session records what ended it, before the work's own failure is thrown with the failures of both suppressed on it.
 *
 * <p>An interrupted cleanup step leaves the thread interrupted.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CleanupFailures {
	/**
	 * Runs one cleanup step.
	 *
	 * @param step the step to run
	 * @param first the first failure of the earlier steps, or {@code null} when none failed
	 * @return the first failure, which is the step's own when no earlier step failed
	 */
	static @Nullable Throwable attempt(@NotNull Cleanup step, @Nullable Throwable first) {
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
	 * Runs work that returns nothing and, when it fails, undoes what it acquired: the work's failure is thrown with
	 * the undo's suppressed on it unless it is the same failure.
	 *
	 * @param undo releases what the work acquired
	 * @param work the work to run
	 * @param <X> the checked exception the work may throw
	 * @throws X when the work fails with it
	 */
	static <X extends Exception> void undoing(@NotNull Cleanup undo, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
			throw failure;
		}
	}

	/**
	 * Runs work and, when it fails, hands its failure to a report before throwing it: the report's own failure is
	 * suppressed on the work's unless it is the same failure.
	 *
	 * @param report records the failure, for example in what the session tells its client
	 * @param work the work to run
	 * @param <X> the checked exception the work may throw
	 * @throws X when the work fails with it
	 */
	static <X extends Exception> void reporting(@NotNull Report report, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			undo(() -> report.failed(failure), failure);
			throw failure;
		}
	}

	private static void undo(Cleanup undo, Throwable failure) {
		Throwable undone = attempt(undo, null);
		if (undone != null) add(failure, undone);
	}

	/**
	 * A cleanup step, which may fail with a checked exception of its own, as {@link AutoCloseable#close()} may.
	 */
	@FunctionalInterface
	interface Cleanup {
		/**
		 * Runs the step.
		 *
		 * @throws Exception when the step fails
		 */
		void run() throws Exception;
	}

	/**
	 * Records the failure that ended some work.
	 */
	@FunctionalInterface
	interface Report {
		/**
		 * Records the failure.
		 *
		 * @param failure what ended the work
		 */
		void failed(@NotNull Throwable failure);
	}

	/**
	 * Work that returns nothing and may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception
	 */
	@FunctionalInterface
	interface Action<X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @throws X when the work fails
		 */
		void run() throws X;
	}
}
