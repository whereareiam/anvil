package me.whereareiam.anvil.capability.packets.java;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * The rule by which a packet tap binding undoes what failed work acquired: the work's failure is reported, with the
 * undo's failure suppressed on it.
 *
 * <p>Work that acquires something undoes it when it fails, through {@link #undoing(Undo, Step)}:</p>
 *
 * <pre>{@code
 * CleanupFailures.undoing(() -> receivers.remove(id), () -> channel.request(operation, request));
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CleanupFailures {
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
	static <T, X extends Exception> @NotNull T undoing(@NotNull Undo undo, @NotNull Step<T, X> work) throws X {
		try {
			return work.run();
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
	 * Work that returns a value and may throw a checked exception of its own.
	 *
	 * @param <T> what the work returns
	 * @param <X> the checked exception it may throw
	 */
	@FunctionalInterface
	interface Step<T, X extends Exception> {
		/**
		 * Runs the work.
		 *
		 * @return what the work produced
		 * @throws X when the work failed
		 */
		@NotNull T run() throws X;
	}
}
