package me.whereareiam.anvil.tooling.api.model;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDescriptor;
import me.whereareiam.anvil.tooling.api.model.process.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Immutable state of one runner session; retained after stop or failure.
 */
@Value
public class SessionSnapshot {
	/**
	 * Identity allocated for this environment, or null before the first start.
	 */
	@Nullable String sessionId;
	/**
	 * Fully qualified definition class that owns the selected scenario, or null before selection.
	 */
	@Nullable String definition;
	/**
	 * Selected scenario's stable name, or null before selection.
	 */
	@Nullable String scenario;
	/**
	 * Declared default process used for joining the environment.
	 */
	@Nullable String entrypoint;
	/**
	 * Selected scenario's resolved presentation label.
	 */
	@Nullable String displayName;
	/**
	 * Foreground environment lifecycle, distinct from an automated test's result.
	 */
	@NotNull SessionState state;
	/**
	 * Whether whole-scenario startup and its setup hook have completed for this run.
	 * Individual process starts leave this false until the scenario is started as a whole.
	 */
	boolean setupComplete;
	/**
	 * Observed process generations, including retained final states after cleanup.
	 */
	@NotNull List<ProcessSnapshot> processes;
	/**
	 * Currently registered player identities.
	 */
	@NotNull List<PlayerDescriptor> players;
	/**
	 * Contributed actions bound to supported runtime targets with their current availability.
	 */
	@NotNull List<ActionDescriptor> actions;

	/**
	 * Portable contributed values for scenarios, processes, and players.
	 */
	@NotNull List<ObservationDescriptor> observations;

	/**
	 * Retained lifecycle failure diagnostics, or null when no failure has been recorded.
	 */
	@Nullable String failure;

	/**
	 * Creates a snapshot that keeps immutable copies of the lists it is given.
	 */
	@Builder(toBuilder = true)
	@Jacksonized
	private SessionSnapshot(
			@Nullable String sessionId,
			@Nullable String definition,
			@Nullable String scenario,
			@Nullable String entrypoint,
			@Nullable String displayName,
			@NotNull SessionState state,
			boolean setupComplete,
			List<ProcessSnapshot> processes,
			List<PlayerDescriptor> players,
			List<ActionDescriptor> actions,
			List<ObservationDescriptor> observations,
			@Nullable String failure
	) {
		this.sessionId = sessionId;
		this.definition = definition;
		this.scenario = scenario;
		this.entrypoint = entrypoint;
		this.displayName = displayName;

		this.state = state;
		this.setupComplete = setupComplete;

		this.processes = List.copyOf(processes);
		this.players = List.copyOf(players);
		this.actions = List.copyOf(actions);
		this.observations = List.copyOf(observations);
		this.failure = failure;
	}

	/**
	 * Builds a snapshot; a list it is not given stays empty, and a list it is given replaces the one it had.
	 */
	public static final class SessionSnapshotBuilder {
		private @NotNull List<ProcessSnapshot> processes = List.of();
		private @NotNull List<PlayerDescriptor> players = List.of();
		private @NotNull List<ActionDescriptor> actions = List.of();
		private @NotNull List<ObservationDescriptor> observations = List.of();
	}
}
