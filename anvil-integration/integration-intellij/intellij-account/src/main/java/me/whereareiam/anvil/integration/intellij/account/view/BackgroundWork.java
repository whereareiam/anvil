package me.whereareiam.anvil.integration.intellij.account.view;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Runs what the account window must not wait for away from the event thread, and reports the outcome back on it.
 * <p>
 * The window counts as busy while a step or a reload runs. Nothing is reported once the window has closed.
 */
@RequiredArgsConstructor
public final class BackgroundWork {
	private final @NotNull Project project;
	private final @NotNull BooleanSupplier disposed;
	private final @NotNull Consumer<Boolean> busy;
	private final @NotNull Consumer<String> feedback;

	private boolean running;
	private boolean reloading;
	private long latestReload;

	/**
	 * Runs one step the user asked for.
	 *
	 * @param message what the window says while the step runs
	 * @param completed receives the step's result on the event thread, once the window is no longer busy with it
	 */
	public <T> void run(@NotNull String message, @NotNull Callable<T> step, @NotNull Consumer<T> completed) {
		running = true;
		busyChanged();
		feedback.accept(message);
		execute(step, result -> {
			finishRun("");
			completed.accept(result);
		}, failure -> finishRun("Could not complete the operation: " + failure.getMessage()));
	}

	/**
	 * Loads what the window shows. Only the latest reload is reported, so an older one never replaces its result.
	 *
	 * @param completed receives what was loaded on the event thread
	 */
	<T> void reload(@NotNull Callable<T> load, @NotNull Consumer<T> completed) {
		if (closed()) return;

		long reload = ++latestReload;
		reloading = true;
		busyChanged();
		feedback.accept("Loading project accounts…");
		execute(load, loaded -> {
			if (reload != latestReload) return;

			finishReload();
			completed.accept(loaded);
		}, failure -> {
			if (reload != latestReload) return;

			finishReload();
			feedback.accept("Could not load project accounts: " + failure.getMessage());
		});
	}

	private void finishRun(@NotNull String message) {
		running = false;
		busyChanged();
		feedback.accept(message);
	}

	private void finishReload() {
		reloading = false;
		busyChanged();
	}

	private void busyChanged() {
		busy.accept(running || reloading);
	}

	private boolean closed() {
		return disposed.getAsBoolean() || project.isDisposed();
	}

	private <T> void execute(@NotNull Callable<T> step, @NotNull Consumer<T> completed, @NotNull Consumer<Exception> failed) {
		ApplicationManager.getApplication().executeOnPooledThread(() -> {
			try {
				T result = step.call();
				report(() -> completed.accept(result));
			} catch (Exception failure) {
				report(() -> failed.accept(failure));
			}
		});
	}

	private void report(@NotNull Runnable outcome) {
		ApplicationManager.getApplication().invokeLater(() -> {
			if (!closed()) outcome.run();
		}, ModalityState.any());
	}
}
