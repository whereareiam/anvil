package me.whereareiam.anvil.player.library.mcprotocol.worker.host.event;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * What happened to one player's events: the latest events and failures, for a wait that times out, and the first
 * failure, which fails the player.
 */
@RequiredArgsConstructor
final class PlayerEventLog {
	private static final int HISTORY_LIMIT = 80;

	private final @NotNull Consumer<String> diagnostics;
	private final AtomicReference<IllegalStateException> failure = new AtomicReference<>();
	private final Deque<String> history = new ArrayDeque<>();

	void remember(@NotNull String event) {
		synchronized (history) {
			history.addLast(event);
			while (history.size() > HISTORY_LIMIT) history.removeFirst();
		}
	}

	/**
	 * Records the player's failure, unless one was recorded already, and reports it to the worker's diagnostics.
	 */
	void fail(@NotNull String message, @NotNull Throwable cause) {
		IllegalStateException eventFailure = new IllegalStateException(message, cause);
		if (!failure.compareAndSet(null, eventFailure)) return;

		remember(message + ": " + cause.getClass().getSimpleName());
		diagnostics.accept(message + ": " + cause.getClass().getSimpleName());
	}

	/**
	 * Throws a new exception for the recorded failure, so that every caller, such as a wait and the cleanup after it,
	 * reports it from its own stack and none suppresses the exception another already threw.
	 */
	void throwIfFailed() {
		IllegalStateException eventFailure = failure.get();
		if (eventFailure != null) throw new IllegalStateException(eventFailure.getMessage(), eventFailure.getCause());
	}

	@NotNull String history() {
		synchronized (history) { return history.toString(); }
	}
}
