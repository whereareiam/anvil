package me.whereareiam.anvil.integration.intellij.scenario.environment.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.scenario.environment.type.EnvironmentStatus;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.process.type.ProcessState;
import me.whereareiam.anvil.tooling.api.scenario.model.ScenarioDescriptor;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One moment of an environment, and what is possible in it.
 * <p>
 * Every answer comes from the same snapshot, so a caller that asks several questions asks them of one state.
 */
@Value
@Builder(toBuilder = true)
public class EnvironmentState {
	/**
	 * The scenario the environment runs.
	 */
	@NotNull ScenarioDescriptor scenario;

	/**
	 * The lifecycle and targets the runner last reported, retained after completion.
	 */
	@NotNull SessionSnapshot snapshot;

	/**
	 * Whether preparation, execution, or cleanup is still active.
	 */
	boolean active;

	/**
	 * Whether the project is being rebuilt for a process that restarts afterwards.
	 */
	boolean rebuilding;

	/**
	 * Returns the overall status of the environment, its processes, and its setup.
	 */
	public @NotNull EnvironmentStatus getStatus() {
		return EnvironmentStatus.of(scenario, snapshot);
	}

	/**
	 * Returns the snapshot of one process, or null before it is created.
	 */
	public @Nullable ProcessSnapshot process(@NotNull String name) {
		return snapshot.processes().stream().filter(process -> process.name().equals(name)).findFirst().orElse(null);
	}

	/**
	 * Reports whether the environment has started and accepts commands.
	 */
	public boolean isRunning() {
		return active && snapshot.state() == SessionState.RUNNING;
	}

	/**
	 * Reports whether a process is ready, so it can be stopped, restarted, or sent commands.
	 */
	public boolean isReady(@NotNull String process) {
		ProcessSnapshot live = process(process);

		return isRunning() && live != null && live.state() == ProcessState.READY;
	}

	/**
	 * Reports whether the environment can be stopped: it is preparing, starting, or running.
	 */
	public boolean canStop() {
		return isRunning() || active && snapshot.state() == SessionState.STARTING;
	}

	/**
	 * Reports whether the whole scenario's remaining work, or one process, can start.
	 *
	 * @param process declared process name, or null for the whole scenario
	 * @return whether starting is possible, with the reason when it is not
	 */
	public @NotNull Availability availability(@Nullable String process) {
		String name = "“" + scenario.displayName() + "”";
		if (!active) return Availability.unavailable(name + " has ended");
		if (snapshot.state() == SessionState.STARTING) return Availability.unavailable(name + " is starting");
		if (!isRunning()) return Availability.unavailable(name + " is stopping");
		if (process == null) return hasWorkLeft() ? Availability.AVAILABLE : Availability.unavailable(name + " is already running");

		return canStart(process) ? Availability.AVAILABLE : Availability.unavailable("This process is already running");
	}

	/**
	 * Starting the whole scenario has work left while its setup is pending or a declared process is not ready.
	 */
	private boolean hasWorkLeft() {
		return !snapshot.setupComplete() || scenario.processes().stream().anyMatch(definition -> !isReady(definition.name()));
	}

	private boolean canStart(@NotNull String process) {
		ProcessSnapshot live = process(process);

		return live == null || live.state() == ProcessState.CREATED || live.state() == ProcessState.STOPPED
				|| live.state() == ProcessState.FAILED;
	}
}
