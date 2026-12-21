package me.whereareiam.anvil.player.library.mcprotocol.worker.host.event;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The one thread that runs a player's event callbacks in order, without a limit on how many wait, and that notices
 * when its callbacks stop finishing.
 */
final class CallbackQueue {
	/**
	 * How long callbacks may wait while none finishes.
	 */
	@Getter
	private final @NotNull Duration stallLimit;
	private final @NotNull ThreadPoolExecutor executor;
	private final AtomicInteger pending = new AtomicInteger();
	/**
	 * When a delivery last finished, or when events began waiting after none did.
	 */
	private volatile long progress = System.nanoTime();
	private volatile @Nullable Thread dispatchThread;

	CallbackQueue(@NotNull String player, @NotNull Duration stallLimit) {
		this.stallLimit = stallLimit;
		this.executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(),
				action -> Thread.ofVirtual().name("anvil-player-events-" + player).unstarted(() -> {
					dispatchThread = Thread.currentThread();
					action.run();
				}));
	}

	/**
	 * Returns how many callbacks wait while none finished within the stall limit, or 0 while they make progress.
	 */
	int stalled() {
		int waiting = pending.get();
		if (waiting > 0 && System.nanoTime() - progress > stallLimit.toNanos()) return waiting;

		return 0;
	}

	/**
	 * Queues a callback whose end counts as progress.
	 */
	void submit(@NotNull Runnable callback) {
		if (pending.getAndIncrement() == 0) progress = System.nanoTime();
		executor.execute(() -> {
			try {
				callback.run();
			} finally {
				progress = System.nanoTime();
				pending.decrementAndGet();
			}
		});
	}

	/**
	 * Queues a last action after the callbacks already queued.
	 */
	void finish(@NotNull Runnable action) {
		executor.execute(action);
		executor.shutdown();
	}

	boolean onDispatchThread() {
		return Thread.currentThread() == dispatchThread;
	}

	boolean isShutdown() {
		return executor.isShutdown();
	}

	/**
	 * Drops the callbacks that have not started.
	 */
	void clear() {
		executor.getQueue().clear();
	}

	/**
	 * Lets the queued callbacks finish and accepts no more.
	 */
	void shutdown() {
		executor.shutdown();
	}

	/**
	 * Interrupts the running callback and drops the others.
	 */
	void shutdownNow() {
		executor.shutdownNow();
	}

	/**
	 * Waits for the callbacks to finish after a shutdown.
	 *
	 * @return whether they finished within the timeout
	 */
	boolean awaitTermination(@NotNull Duration timeout) throws InterruptedException {
		return executor.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS);
	}
}
