package me.whereareiam.anvil.player.library.mcprotocol;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The rule every MCProtocolLib worker, worker host and client pool finishes by: each step runs even when an earlier
 * one failed, and the first failure is reported with the later ones suppressed on it.
 *
 * <p>An owner threads the first failure through its steps and rethrows it at the end:</p>
 *
 * <pre>{@code
 * Throwable failure = null;
 * for (Subscription subscription : subscriptions)
 *     failure = CleanupFailures.attempt(subscription::close, failure);
 * CleanupFailures.rethrow(failure);
 * }</pre>
 *
 * <p>Work that acquires something undoes it when it fails, through {@link #undoing(Undo, Step)}:</p>
 *
 * <pre>{@code
 * CleanupFailures.undoing(() -> receivers.remove(id), () -> channel.request(operation, request));
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CleanupFailures {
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
	 * Runs work and, when it fails, undoes what it acquired: the work's failure is thrown with the undo's suppressed
	 * on it unless it is the same failure. An undo interrupted while it waits keeps the thread interrupted.
	 *
	 * @param undo undoes what the work acquired; runs only when the work fails
	 * @param work the work
	 * @param <T> what the work returns
	 * @param <X> the checked exception the work may throw
	 * @return what the work returned
	 * @throws X the work's own failure
	 */
	public static <T, X extends Exception> @NotNull T undoing(@NotNull Undo undo, @NotNull Step<T, X> work) throws X {
		try {
			return work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
			throw failure;
		}
	}

	/**
	 * Runs work that returns nothing and, when it fails, undoes what it acquired: the work's failure is thrown with
	 * the undo's suppressed on it unless it is the same failure. An undo interrupted while it waits keeps the thread
	 * interrupted.
	 *
	 * @param undo undoes what the work acquired; runs only when the work fails
	 * @param work the work
	 * @param <X> the checked exception the work may throw
	 * @throws X the work's own failure
	 */
	public static <X extends Exception> void undoing(@NotNull Undo undo, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
			throw failure;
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
		if (first instanceof RuntimeException) throw (RuntimeException) first;
		if (first instanceof Error) throw (Error) first;
	}

	private static void undo(Undo undo, Throwable failure) {
		try {
			undo.run();
		} catch (Throwable undoFailure) {
			if (undoFailure instanceof InterruptedException) Thread.currentThread().interrupt();
			add(failure, undoFailure);
		}
	}

	/**
	 * Undoes what failed work acquired.
	 */
	@FunctionalInterface
	public interface Undo {
		/**
		 * Undoes what the work acquired.
		 *
		 * @throws Exception when undoing failed; the failure is suppressed on the work's own
		 */
		void run() throws Exception;
	}

	/**
	 * Work that returns a value and may throw a checked exception of its own.
	 *
	 * @param <T> what the work returns
	 * @param <X> the checked exception it may throw
	 */
	@FunctionalInterface
	public interface Step<T, X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @return what the work produced
		 * @throws X when the work failed
		 */
		@NotNull T run() throws X;
	}

	/**
	 * Work that returns nothing and may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception it may throw
	 */
	@FunctionalInterface
	public interface Action<X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @throws X when the work failed
		 */
		void run() throws X;
	}
}
