package me.whereareiam.anvil.integration.intellij.scenario.tooling;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Delivers one launch's events to its listeners until the launch finishes or a listener's owner is disposed.
 */
@RequiredArgsConstructor
final class LaunchListeners implements AutoCloseable {
	private final @NotNull Consumer<Throwable> failures;
	private final @NotNull List<LaunchListener> listeners = new CopyOnWriteArrayList<>();
	private final @NotNull List<Disposable> subscriptions = new CopyOnWriteArrayList<>();
	private volatile boolean closed;

	void subscribe(@NotNull LaunchListener listener, @NotNull Disposable owner) {
		Disposable subscription = Disposer.newDisposable("Anvil tooling launch listener");
		if (!Disposer.tryRegister(owner, subscription)) return;

		Disposer.register(subscription, () -> {
			listeners.remove(listener);
			subscriptions.remove(subscription);
		});
		listeners.add(listener);
		subscriptions.add(subscription);
		// A launch that finished while subscribing releases the registration here instead of in close().
		if (closed) Disposer.dispose(subscription);
	}

	/**
	 * Delivers an event to every listener. One that throws receives nothing more, and its failure is reported.
	 */
	void deliver(@NotNull Consumer<LaunchListener> event) {
		for (LaunchListener listener : listeners) {
			try {
				event.accept(listener);
			} catch (RuntimeException | Error failure) {
				listeners.remove(listener);
				failures.accept(failure);
			}
		}
	}

	/**
	 * Releases every registration, so a long-lived owner does not retain a finished launch.
	 */
	@Override
	public void close() {
		closed = true;
		subscriptions.forEach(Disposer::dispose);
		listeners.clear();
	}
}
