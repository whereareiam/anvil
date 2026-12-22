package me.whereareiam.anvil.runner.session;

import lombok.Getter;
import me.whereareiam.anvil.api.presentation.model.PresentationMetadata;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.runner.scenario.DisplayNameResolver;
import me.whereareiam.anvil.runner.scenario.ScenarioRepository;
import me.whereareiam.anvil.tooling.api.model.PlayerDescriptor;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.process.type.ProcessState;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import me.whereareiam.anvil.tooling.extension.api.ToolingRegistry;
import org.jetbrains.annotations.NotNull;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.stream.Stream;

/**
 * Projects one runner session's scenario into the snapshot its clients read: the state, the processes, players and
 * tooling contributions, and the failure that ended the scenario. The snapshot stays readable while the session's
 * lifecycle blocks; every change comes from the session's serialized lifecycle.
 */
public final class SessionProjection {
	private final @NotNull ToolingRegistry extensions;
	/**
	 * The console that follows the processes of the session's scenario.
	 */
	@Getter
	private final @NotNull SessionConsole console;
	/**
	 * The last projected snapshot, as it was projected.
	 */
	@Getter
	private volatile @NotNull SessionSnapshot latest = SessionSnapshot.builder().state(SessionState.IDLE).build();

	/**
	 * Creates the projection of an idle session.
	 *
	 * @param extensions registry describing the actions and observations of the running scenario
	 */
	public SessionProjection(@NotNull ToolingRegistry extensions) {
		this.extensions = extensions;
		this.console = new SessionConsole(() -> latest.sessionId());
	}

	/**
	 * Returns the latest snapshot with the processes the console follows now.
	 *
	 * @return the snapshot a client reads
	 */
	public @NotNull SessionSnapshot snapshot() {
		return latest.toBuilder().processes(console.descriptors()).build();
	}

	/**
	 * Begins the projection of a new environment for a selected scenario: a new session ID, the scenario's labels and
	 * the starting state.
	 *
	 * @param selected the selected definition and its evaluated scenario
	 */
	public void begin(@NotNull ScenarioRepository.Entry selected) {
		AnvilScenario scenario = selected.scenario();
		Map<String, PresentationMetadata> labels = new LinkedHashMap<>();
		Stream.concat(scenario.servers().stream(), scenario.proxies().stream())
				.filter(component -> component.metadata() != null)
				.forEach(component -> labels.put(component.name(), component.metadata()));
		console.beginRun(labels);
		latest = SessionSnapshot.builder()
				.sessionId(UUID.randomUUID().toString())
				.definition(selected.definition())
				.scenario(scenario.name())
				.entrypoint(scenario.entrypoint())
				.displayName(DisplayNameResolver.resolve(scenario.name(), scenario.metadata()))
				.state(SessionState.STARTING)
				.build();
	}

	/**
	 * Records the state the session's scenario is in.
	 *
	 * @param state the current state
	 */
	public void state(@NotNull SessionState state) {
		latest = latest.toBuilder().state(state).build();
	}

	/**
	 * Records that the scenario started and is running.
	 *
	 * @param setupComplete whether every process started and the scenario's setup ran
	 */
	public void started(boolean setupComplete) {
		latest = latest.toBuilder().state(SessionState.RUNNING).setupComplete(setupComplete).build();
	}

	/**
	 * Records that the scenario's setup ran once every process started.
	 */
	public void completeSetup() {
		latest = latest.toBuilder().setupComplete(true).build();
	}

	/**
	 * Tells whether no failure ended the scenario.
	 *
	 * @return {@code true} when the snapshot records no failure
	 */
	public boolean healthy() {
		return latest.failure() == null;
	}

	/**
	 * Records that the scenario finished: stopped, or failed when a failure ended it, with every process stopped and no
	 * players or tooling contributions left.
	 */
	public void finished() {
		latest = latest.toBuilder().state(healthy() ? SessionState.STOPPED : SessionState.FAILED)
				.processes(latest.processes().stream()
						.map(process -> process.toBuilder().state(ProcessState.STOPPED).build())
						.toList())
				.players(List.of()).actions(List.of()).observations(List.of()).build();
	}

	/**
	 * Projects the scenario's processes, players and tooling contributions, and marks a running scenario failed once
	 * one of its processes failed.
	 *
	 * @param context the session's scenario
	 */
	public void refresh(@NotNull ScenarioContext context) {
		context.processes().all().forEach(console::processCreated);
		List<ProcessSnapshot> processes = console.descriptors();
		List<PlayerDescriptor> players = context.players().all().stream().map(player -> PlayerDescriptor.builder()
				.name(player.name()).displayName(DisplayNameResolver.resolve(player.name(), player.metadata()))
				.build()).toList();
		latest = latest.toBuilder().processes(processes).players(players)
				.actions(extensions.actions(context)).observations(extensions.observations(context)).build();
		if (latest.state() == SessionState.RUNNING && processes.stream().anyMatch(process -> process.state() == ProcessState.FAILED))
			latest = latest.toBuilder().state(SessionState.FAILED).failure("A scenario process failed; inspect retained logs.").build();
	}

	/**
	 * Records the failure of work on the scenario: a cancelled start stops it without a failure, any other failure
	 * fails it.
	 *
	 * @param failure what ended the work
	 */
	public void workFailed(@NotNull Throwable failure) {
		if (cancelled(failure)) {
			latest = latest.toBuilder().state(SessionState.STOPPED).failure(null).build();
			return;
		}

		fail(failure);
	}

	/**
	 * Records the failure that ended the scenario, with its stack trace.
	 *
	 * @param failure what ended the scenario
	 */
	public void fail(@NotNull Throwable failure) {
		StringWriter text = new StringWriter();
		failure.printStackTrace(new PrintWriter(text));
		latest = latest.toBuilder().state(SessionState.FAILED).failure(text.toString()).build();
	}

	private static boolean cancelled(Throwable failure) {
		boolean interrupted = false;
		for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
			if (cause.getSuppressed().length != 0) return false;
			if (cause instanceof InterruptedException || cause instanceof CancellationException) interrupted = true;
		}

		return interrupted;
	}
}
