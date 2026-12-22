package me.whereareiam.anvil.engine.scenario;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.AnvilException;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.ScenarioAttachment;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.exception.ScenarioStartupException;
import me.whereareiam.anvil.api.scenario.extension.ScenarioExtension;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.engine.CleanupFailures;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Applies global scenario additions and setup around a scoped context, owning every attachment.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ScenarioSession implements ScenarioContext {
	private final ScenarioContext context;
	private final Consumer<ScenarioSession> onClosed;
	private final List<ScenarioExtension> extensions;
	private final Consumer<Runnable> startup;
	private final ObserverGuard observers;

	private final List<ScenarioAttachment> attachments = new ArrayList<>();
	/**
	 * Changes only under this session's monitor; read without it to tell whether the session finished.
	 */
	private volatile Phase phase = Phase.CREATED;

	/**
	 * Owns an explicitly prepared context and defers global contributions until its full start.
	 *
	 * @param context prepared scoped resources
	 * @param extensions ready-only global contributions
	 * @param onClosed registration cleanup
	 * @param startup engine-owned startup serialization and close guard
	 * @param observers engine guard that rejects finishing from a process observer
	 * @return unstarted global session
	 */
	public static @NotNull ScenarioSession prepare(
			@NotNull ScenarioContext context,
			@NotNull List<ScenarioExtension> extensions,
			@NotNull Consumer<ScenarioSession> onClosed,
			@NotNull Consumer<Runnable> startup,
			@NotNull ObserverGuard observers
	) {
		return new ScenarioSession(context, onClosed, extensions, startup, observers);
	}

	@Override
	public void start() {
		startup.accept(this::completeStart);
	}

	private void completeStart() {
		boolean firstStart = beginStart();
		boolean started = false;

		// Runs outside the monitor, so another thread can finish the scenario and cancel a slow startup.
		try {
			CleanupFailures.undoing(() -> finish(false), () -> {
				context.start();
				if (!firstStart) return;

				for (ScenarioExtension extension : extensions) attach(extension);
				executeSetup();
			});
			started = true;
		} finally {
			endStart(started);
		}
	}

	private synchronized boolean beginStart() {
		if (phase.closed()) throw new IllegalStateException("Cannot start a closed scenario");
		if (phase.starting()) throw new IllegalStateException("Scenario startup is already in progress");

		boolean firstStart = phase == Phase.CREATED;
		phase = firstStart ? Phase.STARTING : Phase.RESTARTING;

		return firstStart;
	}

	/**
	 * Ends a startup without reopening a scenario another thread finished while it ran.
	 */
	private synchronized void endStart(boolean started) {
		if (!phase.starting()) return;
		if (started || phase == Phase.RESTARTING) {
			phase = Phase.STARTED;
			return;
		}

		phase = Phase.CREATED;
	}

	/**
	 * Tells whether this session finished and released what it owned.
	 *
	 * @return true once finishing completed, also when a cleanup step failed
	 */
	public boolean finished() {
		return phase == Phase.FINISHED;
	}

	@Override
	public @NotNull AnvilScenario definition() {
		return context.definition();
	}

	@Override
	public @NotNull ScenarioProcesses processes() {
		return context.processes();
	}

	@Override
	public @NotNull PlayerManager players() {
		return context.players();
	}

	@Override
	public @NotNull AccountManager accounts() {
		return context.accounts();
	}

	@Override
	public void finish(boolean successful) {
		// Checked before the monitor: a parallel startup holds it while another thread runs the observer.
		observers.reject("finish the scenario");
		finishOwned(successful);
	}

	private synchronized void finishOwned(boolean successful) {
		if (phase.closed()) return;

		phase = Phase.CLOSING;
		try {
			release(successful);
		} finally {
			phase = Phase.FINISHED;
			onClosed.accept(this);
		}
	}

	private void release(boolean successful) {
		Throwable failure = null;
		for (ScenarioAttachment attachment : attachments.reversed()) {
			boolean completed = successful && failure == null;
			failure = CleanupFailures.attempt(() -> attachment.finish(completed), failure);
		}

		attachments.clear();
		boolean completed = successful && failure == null;
		failure = CleanupFailures.attempt(() -> context.finish(completed), failure);
		CleanupFailures.rethrow(failure);
	}

	private void attach(ScenarioExtension extension) {
		ScenarioAttachment attachment = Objects.requireNonNull(extension.attach(this), "Scenario extension returned no attachment");
		synchronized (this) {
			if (!phase.closed()) {
				attachments.add(attachment);
				return;
			}
		}

		Throwable failure = CleanupFailures.attempt(
				() -> attachment.finish(false),
				new IllegalStateException("Scenario was closed while installing an extension")
		);
		CleanupFailures.rethrow(failure);
	}

	private void executeSetup() {
		synchronized (this) {
			if (phase.closed()) throw new IllegalStateException("Cannot execute setup for a closed scenario");
		}

		AnvilScenario scenario = definition();
		if (scenario.setupHook() == null) return;

		try {
			scenario.setupHook().execute(this);
		} catch (AnvilException failure) {
			throw failure;
		} catch (Exception failure) {
			throw new ScenarioStartupException(scenario.name(), "Setup failed for scenario '" + scenario.name() + "'", failure);
		}
	}

	/**
	 * Where a session is in its lifecycle; a startup that ends after finishing began leaves the phase as it is.
	 */
	private enum Phase {
		CREATED,
		STARTING,
		STARTED,
		RESTARTING,
		CLOSING,
		FINISHED;

		private boolean starting() {
			return this == STARTING || this == RESTARTING;
		}

		private boolean closed() {
			return this == CLOSING || this == FINISHED;
		}
	}
}
