package me.whereareiam.anvil.environment.execution.managed;

import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicReference;

/**
 * The first failure of an operation whose every step runs even when an earlier one failed, with the later failures
 * suppressed on it. Steps may fail on several threads at once. It also owns rollback: work that undoes what it
 * acquired when it fails, through {@link #undoing(Runnable, Step)}.
 */
public final class FirstFailure {
	private final AtomicReference<Throwable> first = new AtomicReference<>();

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
			undo(undo, failure);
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
			undo(undo, failure);
			throw failure;
		}
	}

	private static void undo(Runnable undo, Throwable failure) {
		FirstFailure rollback = new FirstFailure();
		rollback.add(failure);
		rollback.attempt(undo);
	}

	/**
	 * Runs one step, keeping its failure.
	 *
	 * @param step the step, which runs even when an earlier step failed
	 */
	public void attempt(@NotNull Runnable step) {
		try {
			step.run();
		} catch (RuntimeException | Error failure) {
			add(failure);
		}
	}

	/**
	 * Reports whether a step failed.
	 *
	 * @return whether a failure was kept
	 */
	public boolean happened() {
		return first.get() != null;
	}

	/**
	 * Suppresses the kept failure, if any, on a failure that matters more than it.
	 *
	 * @param failure the failure to throw
	 * @param <X>     the failure's type
	 * @return the same failure
	 */
	public <X extends Throwable> @NotNull X suppressedOn(@NotNull X failure) {
		Throwable recorded = first.get();
		if (recorded != null) failure.addSuppressed(recorded);

		return failure;
	}

	private void add(Throwable failure) {
		if (first.compareAndSet(null, failure)) return;

		Throwable recorded = first.get();
		if (failure != recorded) recorded.addSuppressed(failure);
	}

	/**
	 * Throws the first failure, if any, with the later ones suppressed on it.
	 */
	public void rethrow() {
		Throwable recorded = first.get();
		if (recorded instanceof Error error) throw error;
		if (recorded != null) throw (RuntimeException) recorded;
	}
}
