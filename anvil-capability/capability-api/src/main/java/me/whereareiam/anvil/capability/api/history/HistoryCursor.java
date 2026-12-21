package me.whereareiam.anvil.capability.api.history;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Read position in a history that only grows, such as the messages a player received, for capabilities that hand
 * out watches. A cursor starts at the end of the history when it is created, so it never sees what happened
 * before; {@link #take} moves it past the entry it finds, so the next search continues after it.
 *
 * <pre>{@code
 * HistoryCursor<String> cursor = new HistoryCursor<>(this::history);
 * channel.await(() -> cursor.find(matcher) != null, "receive a matching message", timeout);
 * String message = cursor.take(matcher);
 * }</pre>
 *
 * <p>A capability whose history has no channel to wait through, such as one a process's agent reports, waits with
 * {@link #await}, which reads the history again until a matching entry arrives:</p>
 *
 * <pre>{@code
 * cursor.await(matcher, timeout, () -> "Player 'Alice' did not join 'lobby' within " + timeout);
 * PlatformEvent join = cursor.take(matcher);
 * }</pre>
 *
 * @param <T> history entry
 */
public final class HistoryCursor<T> {
	private static final Duration READ_INTERVAL = Duration.ofMillis(25);

	private final Supplier<List<T>> history;
	private int position;

	/**
	 * Creates a cursor at the current end of a history.
	 *
	 * @param history supplies the whole history, oldest entry first; an entry once listed keeps its position
	 */
	public HistoryCursor(@NotNull Supplier<List<T>> history) {
		this.history = history;
		this.position = history.get().size();
	}

	/**
	 * Finds the first entry after the cursor that satisfies a condition, without moving the cursor.
	 *
	 * @param matcher condition on an entry
	 * @return the first matching entry, or null when none has been recorded yet
	 */
	public synchronized @Nullable T find(@NotNull Predicate<T> matcher) {
		List<T> entries = history.get();
		for (int index = position; index < entries.size(); index++)
			if (matcher.test(entries.get(index))) return entries.get(index);

		return null;
	}

	/**
	 * Finds the first entry after the cursor that satisfies a condition and moves the cursor directly after it.
	 *
	 * @param matcher condition on an entry
	 * @return the first matching entry, or null when none has been recorded yet, which leaves the cursor in place
	 */
	public synchronized @Nullable T take(@NotNull Predicate<T> matcher) {
		List<T> entries = history.get();
		for (int index = position; index < entries.size(); index++) {
			if (!matcher.test(entries.get(index))) continue;

			position = index + 1;
			return entries.get(index);
		}

		return null;
	}

	/**
	 * Waits until an entry after the cursor satisfies a condition, without moving the cursor, as {@link #find} does;
	 * {@link #take} then moves past it. The history is read again every 25 milliseconds, without holding the cursor in
	 * between, and once more when the timeout has passed.
	 *
	 * @param matcher condition on an entry
	 * @param timeout maximum positive wait
	 * @param failure the whole message of the failure when no entry matched in time, read only then, so it can
	 * describe what the history held at that moment
	 * @return the first matching entry
	 * @throws IllegalArgumentException when the timeout is not positive
	 * @throws IllegalStateException with the failure's message when no entry matched within the timeout, or when the
	 * waiting thread was interrupted, whose interrupt status stays set
	 */
	public @NotNull T await(@NotNull Predicate<T> matcher, @NotNull Duration timeout, @NotNull Supplier<String> failure) {
		if (timeout.isNegative() || timeout.isZero()) throw new IllegalArgumentException("timeout must be positive");

		long deadline = System.nanoTime() + timeout.toNanos();
		while (true) {
			T entry = find(matcher);
			if (entry != null) return entry;
			if (System.nanoTime() >= deadline) throw new IllegalStateException(failure.get());

			pause();
		}
	}

	/**
	 * Returns the entries after the cursor without moving it.
	 *
	 * @return entries recorded after the cursor, oldest first
	 */
	public synchronized @NotNull List<T> unread() {
		List<T> entries = history.get();
		return List.copyOf(entries.subList(Math.min(position, entries.size()), entries.size()));
	}

	private static void pause() {
		try {
			Thread.sleep(READ_INTERVAL.toMillis());
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while waiting for an entry of a history", exception);
		}
	}
}
