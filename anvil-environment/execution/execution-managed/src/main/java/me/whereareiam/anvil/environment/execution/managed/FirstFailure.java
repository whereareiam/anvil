package me.whereareiam.anvil.environment.execution.managed;

import java.util.concurrent.atomic.AtomicReference;

/**
 * The first failure of an operation whose every step runs even when an earlier one failed, with the later failures
 * suppressed on it. Steps may fail on several threads at once.
 */
final class FirstFailure {
	private final AtomicReference<Throwable> first = new AtomicReference<>();

	/**
	 * Runs one step, keeping its failure.
	 */
	void attempt(Runnable step) {
		try {
			step.run();
		} catch (RuntimeException | Error failure) {
			add(failure);
		}
	}

	boolean happened() {
		return first.get() != null;
	}

	private void add(Throwable failure) {
		if (first.compareAndSet(null, failure)) return;

		Throwable recorded = first.get();
		if (failure != recorded) recorded.addSuppressed(failure);
	}

	/**
	 * Throws the first failure, if any.
	 */
	void rethrow() {
		Throwable recorded = first.get();
		if (recorded instanceof Error error) throw error;
		if (recorded != null) throw (RuntimeException) recorded;
	}
}
