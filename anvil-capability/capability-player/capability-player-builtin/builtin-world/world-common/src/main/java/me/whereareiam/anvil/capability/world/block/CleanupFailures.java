package me.whereareiam.anvil.capability.world.block;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * The rule by which a block view undoes what failed work acquired: the work's failure is reported, with the
 * undo's failure suppressed on it.
 *
 * <p>Work that acquires something undoes it when it fails, through {@link #undoing(Undo, Action)}:</p>
 *
 * <pre>{@code
 * CleanupFailures.undoing(() -> receivers.remove(id), () -> channel.request(operation, request));
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CleanupFailures {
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
	static <X extends Exception> void undoing(@NotNull Undo undo, @NotNull Action<X> work) throws X {
		try {
			work.run();
		} catch (Throwable failure) {
			undo(undo, failure);
			throw failure;
		}
	}

	private static void undo(Undo undo, Throwable failure) {
		try {
			undo.run();
		} catch (Throwable undoFailure) {
			if (undoFailure instanceof InterruptedException) Thread.currentThread().interrupt();
			if (undoFailure != failure) failure.addSuppressed(undoFailure);
		}
	}

	/**
	 * Undoes what failed work acquired.
	 */
	@FunctionalInterface
	interface Undo {
		/**
		 * Undoes what the work acquired.
		 *
		 * @throws Exception when undoing failed; the failure is suppressed on the work's own
		 */
		void run() throws Exception;
	}

	/**
	 * Work that returns nothing and may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception it may throw
	 */
	@FunctionalInterface
	interface Action<X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @throws X when the work failed
		 */
		void run() throws X;
	}
}
