package me.whereareiam.anvil.runner.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.runner.scenario.ScenarioRepository;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Runs the scenario of one runner session: it creates the session's engine at the first start, prepares and starts
 * the selected scenario, runs work on it and finishes it, and records each step in the session's projection. Work that
 * fails gives the scenario up as failed. The session serializes every call.
 */
@RequiredArgsConstructor
public final class ScenarioRun implements AutoCloseable {
	private final @NotNull Supplier<ScenarioEngine> engineFactory;
	private final @NotNull SessionProjection projection;
	private @Nullable ScenarioEngine engine;
	private @Nullable ScenarioContext context;

	/**
	 * Finishes the current scenario, then prepares the selected one and starts it whole or only one of its processes.
	 *
	 * @param selected the selected definition and its evaluated scenario
	 * @param process the one process to start, or {@code null} to start the whole scenario
	 */
	public void start(@NotNull ScenarioRepository.Entry selected, @Nullable String process) {
		stop();
		projection.begin(selected);
		CleanupFailures.reporting(projection::workFailed, () -> {
			if (engine == null) engine = engineFactory.get();
			ScenarioContext acquired = engine.prepare(selected.scenario(), projection.console()::processCreated);
			context = acquired;
			CleanupFailures.undoing(() -> abandon(acquired), () -> {
				if (process == null) acquired.start();
				else acquired.processes().start(process);
				projection.started(process == null);
			});
		});
	}

	/**
	 * Returns the scenario once it runs and is ready for commands.
	 *
	 * @return the running scenario
	 * @throws IllegalStateException when no scenario is ready for commands
	 */
	public @NotNull ScenarioContext running() {
		if (context == null || projection.latest().state() != SessionState.RUNNING)
			throw new IllegalStateException("No scenario is ready for commands");

		return context;
	}

	/**
	 * Runs work on the running scenario; when it fails, the scenario is given up as failed and the projection records
	 * why.
	 *
	 * @param current the running scenario
	 * @param work the work to run
	 */
	public void abandoningOnFailure(@NotNull ScenarioContext current, @NotNull Runnable work) {
		CleanupFailures.reporting(projection::workFailed, () -> CleanupFailures.undoing(() -> abandon(current), work::run));
	}

	/**
	 * Projects the current scenario, when there is one.
	 */
	public void refresh() {
		if (context != null) projection.refresh(context);
	}

	/**
	 * Finishes the current scenario, as failed when a failure ended it, and forgets it.
	 */
	public void stop() {
		if (context == null) return;
		ScenarioContext current = context;
		projection.state(SessionState.STOPPING);
		try {
			CleanupFailures.reporting(projection::fail, () -> {
				current.finish(projection.healthy());
				projection.finished();
			});
		} finally {
			context = null;
		}
	}

	/**
	 * Finishes the current scenario and closes the engine, when one was created.
	 */
	@Override
	public void close() {
		try (ScenarioEngine owned = engine) {
			stop();
		}
	}

	/**
	 * Gives up a scenario whose work failed: the run forgets it and finishes it as failed.
	 */
	private void abandon(ScenarioContext failed) {
		context = null;
		failed.finish(false);
	}
}
