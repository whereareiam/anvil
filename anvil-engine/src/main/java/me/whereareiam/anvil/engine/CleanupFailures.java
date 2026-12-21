package me.whereareiam.anvil.engine;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.exception.AnvilException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The rule the engine and the scenarios it assembles release what they own by: each cleanup step runs even when an
 * earlier one failed, the first failure is reported with the later ones suppressed on it, and work that fails undoes
 * what it acquired before its own failure is thrown.
 *
 * <p>An owner threads the first failure through its steps and rethrows it at the end:</p>
 *
 * <pre>{@code
 * Throwable failure = CleanupFailures.attempt(players::close, null);
 * failure = CleanupFailures.attempt(processes::close, failure);
 * CleanupFailures.rethrow(failure);
 * }</pre>
 *
 * <p>Work that acquires something undoes it when it fails:</p>
 *
 * <pre>{@code
 * return CleanupFailures.undoing(registration::close, () -> registration.build(options));
 * }</pre>
 *
 * <p>An interrupted cleanup step leaves the thread interrupted.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CleanupFailures {
	/**
	 * Runs one cleanup step.
	 *
	 * @param step the step to run
	 * @param first the first failure of the earlier steps, or {@code null} when none failed
	 * @return the first failure, which is the step's own when no earlier step failed
	 */
	public static @Nullable Throwable attempt(@NotNull Cleanup step, @Nullable Throwable first) {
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
	public static @NotNull Throwable add(@Nullable Throwable first, @NotNull Throwable failure) {
		if (first == null) return failure;
		if (first != failure) first.addSuppressed(failure);

		return first;
	}

	/**
	 * Throws the first failure, if any. A checked failure, which only a resource's {@code close} can raise, is
	 * thrown as the cause of an {@link AnvilException}.
	 *
	 * @param first the first failure, or {@code null} when every step completed
	 */
	public static void rethrow(@Nullable Throwable first) {
		switch (first) {
			case null -> {
			}
			case RuntimeException runtime -> throw runtime;
			case Error error -> throw error;
			default -> throw new AnvilException("Could not release resources", first);
		}
	}

	/**
	 * Closes every resource in order, each even when an earlier one failed.
	 *
	 * @param resources the resources to close, in the order they close
	 */
	public static void closeAll(@NotNull List<? extends AutoCloseable> resources) {
		Throwable failure = null;
		for (AutoCloseable resource : resources)
			failure = attempt(resource::close, failure);

		rethrow(failure);
	}

	/**
	 * Runs work and, when it fails, undoes what it acquired: the work's failure is thrown with the undo's suppressed
	 * on it unless it is the same failure.
	 *
	 * @param undo releases what the work acquired
	 * @param work the work to run
	 * @param <T> the work's result
	 * @param <X> the checked exception the work may throw
	 * @return the work's result
	 * @throws X when the work fails with it
	 */
	public static <T, X extends Exception> @NotNull T undoing(@NotNull Cleanup undo, @NotNull Step<T, X> work) throws X {
		try {
			return work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
			throw failure;
		}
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
	public static <X extends Exception> void undoing(@NotNull Cleanup undo, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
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
	public interface Cleanup {
		/**
		 * Runs the step.
		 *
		 * @throws Exception when the step fails
		 */
		void run() throws Exception;
	}

	/**
	 * Work that returns a result and may throw a checked exception of its own.
	 *
	 * @param <T> the result
	 * @param <X> the checked exception
	 */
	@FunctionalInterface
	public interface Step<T, X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @return the result
		 * @throws X when the work fails
		 */
		@NotNull T run() throws X;
	}

	/**
	 * Work that returns nothing and may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception
	 */
	@FunctionalInterface
	public interface Action<X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @throws X when the work fails
		 */
		void run() throws X;
	}
}
