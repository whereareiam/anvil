package me.whereareiam.anvil.environment.execution.docker;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The rule every Docker owner finishes and rolls back by: each step runs even when an earlier one failed, and the first
 * failure is reported with the later ones suppressed on it.
 *
 * <p>An owner threads the first failure through its steps and rethrows it at the end, and undoes what work acquired
 * when the work fails:</p>
 *
 * <pre>{@code
 * Throwable failure = CleanupFailures.attempt(network::close, null);
 * failure = CleanupFailures.attempt(docker::close, failure);
 * CleanupFailures.rethrow(failure);
 *
 * return CleanupFailures.undoing(docker::close, () -> new DockerExecutionSession(context, services, docker, settings));
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CleanupFailures {
	/**
	 * Work that returns a value and may throw a checked exception of its own.
	 *
	 * @param <T> the work's result
	 * @param <X> the checked exception the work throws
	 */
	@FunctionalInterface
	public interface Step<T, X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @return the work's result
		 * @throws X when the work fails with its own checked exception
		 */
		@NotNull T run() throws X;
	}

	/**
	 * Work without a result that may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception the work throws
	 */
	@FunctionalInterface
	public interface Action<X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @throws X when the work fails with its own checked exception
		 */
		void run() throws X;
	}

	/**
	 * Runs work and, when it fails, undoes what it acquired: the work's failure is thrown with the undo's suppressed
	 * on it unless it is the same failure.
	 *
	 * @param undo releases what the work acquired, run only when the work fails
	 * @param work the work to run
	 * @param <T> the work's result
	 * @param <X> the checked exception the work throws
	 * @return the work's result
	 * @throws X when the work fails with its own checked exception
	 */
	public static <T, X extends Exception> @NotNull T undoing(@NotNull Runnable undo, @NotNull Step<T, X> work) throws X {
		try {
			return work.run();
		} catch (Throwable failure) {
			attempt(undo, failure);
			throw failure;
		}
	}

	/**
	 * Runs work without a result and, when it fails, undoes what it acquired, like
	 * {@link #undoing(Runnable, Step)}.
	 *
	 * @param undo releases what the work acquired, run only when the work fails
	 * @param work the work to run
	 * @param <X> the checked exception the work throws
	 * @throws X when the work fails with its own checked exception
	 */
	public static <X extends Exception> void undoing(@NotNull Runnable undo, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			attempt(undo, failure);
			throw failure;
		}
	}

	/**
	 * Runs one step.
	 *
	 * @param step the step to run
	 * @param first the first failure of the earlier steps, or {@code null} when none failed
	 * @return the first failure, which is the step's own when no earlier step failed
	 */
	public static @Nullable Throwable attempt(@NotNull Runnable step, @Nullable Throwable first) {
		try {
			step.run();

			return first;
		} catch (RuntimeException | Error failure) {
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
	public static @NotNull Throwable add(@Nullable Throwable first, @NotNull Throwable failure) {
		if (first == null) return failure;
		if (first != failure) first.addSuppressed(failure);

		return first;
	}

	/**
	 * Throws the first failure, if any.
	 *
	 * @param first the first failure, or {@code null} when every step completed
	 */
	public static void rethrow(@Nullable Throwable first) {
		if (first instanceof RuntimeException runtime) throw runtime;
		if (first instanceof Error error) throw error;
	}
}
