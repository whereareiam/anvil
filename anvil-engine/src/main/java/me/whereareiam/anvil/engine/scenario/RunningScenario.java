package me.whereareiam.anvil.engine.scenario;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.account.AccountManager;
import me.whereareiam.anvil.api.process.ProcessGroup;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.engine.CleanupFailures;
import org.jetbrains.annotations.NotNull;

/**
 * Owns the running players and processes, closing players before process finalization.
 */
@RequiredArgsConstructor
public final class RunningScenario implements ScenarioContext {
	private final @NotNull AnvilScenario definition;
	private final @NotNull ProcessGroup processes;
	private final @NotNull PlayerManager players;

	private boolean closed;

	@Override
	public void start() {
		synchronized (this) {
			if (closed) throw new IllegalStateException("Cannot start a finalized scenario");
		}

		// Started outside the monitor, so finishing from another thread can cancel a slow startup.
		CleanupFailures.undoing(() -> finish(false), processes::startAll);
	}

	@Override
	public @NotNull AnvilScenario definition() {
		return definition;
	}

	@Override
	public @NotNull ScenarioProcesses processes() {
		return processes;
	}

	@Override
	public @NotNull PlayerManager players() {
		return players;
	}

	@Override
	public @NotNull AccountManager accounts() {
		return players instanceof AccountManager accounts ? accounts : () -> {
			throw new UnsupportedOperationException("Account discovery is unavailable");
		};
	}

	@Override
	public synchronized void finish(boolean successful) {
		if (closed) return;
		closed = true;

		Throwable failure = CleanupFailures.attempt(players::close, null);
		boolean completed = successful && failure == null;
		failure = CleanupFailures.attempt(() -> processes.finish(completed), failure);
		CleanupFailures.rethrow(failure);
	}
}
