package me.whereareiam.anvil.integration.intellij.scenario.environment.type;

import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.process.type.ProcessState;
import me.whereareiam.anvil.tooling.api.scenario.model.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Overall status of an environment, its processes, and its setup. A running session may still have stopped
 * processes or pending setup.
 */
public enum EnvironmentStatus {
	/**
	 * No environment has been started.
	 */
	NOT_STARTED,
	/**
	 * The session or one of its processes is starting.
	 */
	STARTING,
	/**
	 * The session is available but no process is ready.
	 */
	READY_TO_START,
	/**
	 * At least one, but not every process is ready.
	 */
	PARTIALLY_RUNNING,
	/**
	 * Every process is ready while scenario setup is still pending.
	 */
	SETUP_PENDING,
	/**
	 * The environment is ready for interaction.
	 */
	RUNNING,
	/**
	 * The environment is releasing its resources.
	 */
	STOPPING,
	/**
	 * Cleanup completed.
	 */
	STOPPED,
	/**
	 * Startup or cleanup failed.
	 */
	FAILED;

	/**
	 * Derives the status from a scenario's declaration and its latest snapshot.
	 */
	public static @NotNull EnvironmentStatus of(@NotNull ScenarioDescriptor scenario, @NotNull SessionSnapshot snapshot) {
		switch (snapshot.state()) {
			case IDLE: return NOT_STARTED;
			case STARTING: return STARTING;
			case STOPPING: return STOPPING;
			case STOPPED: return STOPPED;
			case FAILED: return FAILED;
			case RUNNING: break;
		}

		List<ProcessSnapshot> processes = snapshot.processes();
		if (processes.stream().anyMatch(process -> process.state() == ProcessState.FAILED)) return FAILED;
		if (processes.stream().anyMatch(process -> process.state() == ProcessState.STOPPING)) return STOPPING;
		if (processes.stream().anyMatch(process -> process.state() == ProcessState.STARTING)) return STARTING;

		long ready = processes.stream().filter(process -> process.state() == ProcessState.READY).count();
		if (ready == 0) return READY_TO_START;
		if (ready < Math.max(scenario.processes().size(), processes.size())) return PARTIALLY_RUNNING;
		if (scenario.setupAvailable() && !snapshot.setupComplete()) return SETUP_PENDING;

		return RUNNING;
	}
}
