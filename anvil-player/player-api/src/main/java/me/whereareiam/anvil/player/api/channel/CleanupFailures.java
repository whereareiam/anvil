package me.whereareiam.anvil.player.api.channel;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The rule every composite subscription finishes by: each step runs even when an earlier one failed, and the first failure is
 * reported with the later ones suppressed on it.
 *
 * <p>An owner threads the first failure through its steps and rethrows it at the end:</p>
 *
 * <pre>{@code
 * Throwable failure = null;
 * for (Subscription subscription : subscriptions)
 *     failure = CleanupFailures.attempt(subscription::close, failure);
 * CleanupFailures.rethrow(failure);
 * }</pre>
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
	static @Nullable Throwable attempt(@NotNull Runnable step, @Nullable Throwable first) {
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
	static @NotNull Throwable add(@Nullable Throwable first, @NotNull Throwable failure) {
		if (first == null) return failure;
		if (first != failure) first.addSuppressed(failure);

		return first;
	}

	/**
	 * Throws the first failure, if any.
	 *
	 * @param first the first failure, or {@code null} when every step completed
	 */
	static void rethrow(@Nullable Throwable first) {
		if (first instanceof RuntimeException) throw (RuntimeException) first;
		if (first instanceof Error) throw (Error) first;
	}
}
