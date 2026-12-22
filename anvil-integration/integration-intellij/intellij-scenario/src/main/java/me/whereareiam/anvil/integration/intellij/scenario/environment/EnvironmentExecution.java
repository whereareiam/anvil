package me.whereareiam.anvil.integration.intellij.scenario.environment;

import com.intellij.openapi.Disposable;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLog;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLogEntry;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.LaunchListener;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.model.ToolingOutcome;
import me.whereareiam.anvil.tooling.api.ScenarioOperations;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioLaunchRequest;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Follows one environment through its tooling launch: what it reports, and when it has failed or finished.
 */
final class EnvironmentExecution {
	private final @NotNull ToolingLaunch launch;
	private final @Nullable String process;
	private final @NotNull SessionLog log;
	private final @NotNull Runnable changed;

	/**
	 * The selected scenario, enriched once a cold launch has loaded the source's scenarios.
	 */
	@Getter
	private volatile @NotNull ScenarioDescriptor scenario;

	/**
	 * The latest lifecycle and targets, retained after completion.
	 */
	@Getter
	private volatile @NotNull SessionSnapshot snapshot;

	private volatile boolean finished;
	private boolean userStopped;

	EnvironmentExecution(
			@NotNull ToolingLaunch launch,
			@NotNull ScenarioDescriptor scenario,
			@Nullable String process,
			@NotNull SessionLog log,
			@NotNull Runnable changed
	) {
		this.launch = launch;
		this.scenario = scenario;
		this.process = process;
		this.log = log;
		this.changed = changed;

		snapshot = SessionSnapshot.builder().state(SessionState.STARTING)
				.definition(scenario.definition()).scenario(scenario.name())
				.displayName(scenario.displayName()).build();
	}

	/**
	 * Binds to the launch and starts the selected scenario or process once the runner is ready.
	 *
	 * @param owner ends event delivery when disposed; delivery otherwise ends when the launch finishes
	 */
	void start(@NotNull Disposable owner) {
		ScenarioDescriptor selected = scenario;
		launch.subscribe(new LaunchListener() {
			@Override
			public void snapshot(@NotNull SessionSnapshot value) {
				update(value);
			}

			@Override
			public void output(@NotNull SessionLogEntry entry) {
				log.append(entry.getProcess(), entry.getExecutionId(), entry.getSequence(), entry.getText(), entry.isError());
			}

			@Override
			public void failed(@NotNull Throwable failure) {
				fail(failure);
			}
		}, owner);

		launch.outcome().thenAccept(this::complete);
		launch.discover().thenAccept(definitions -> definitions.stream()
				.filter(candidate -> candidate.definition().equals(selected.definition()))
				.findFirst().ifPresent(this::enrich));

		launch.ready().whenComplete((connected, failure) -> {
			if (failure != null) {
				failUnlessStopping(failure);
				return;
			}

			if (launch.isStopping()) return;

			var request = ScenarioLaunchRequest.builder()
					.definition(selected.definition())
					.scenario(selected.name())
					.target(process)
					.build();
			connected.request(ScenarioOperations.START, request).getResult().whenComplete((state, startFailure) -> {
				if (startFailure != null) failUnlessStopping(startFailure);
			});
		});
	}

	@NotNull ScenarioSource source() {
		return launch.getSource();
	}

	boolean isActive() {
		return !finished;
	}

	synchronized void update(@NotNull SessionSnapshot received) {
		if (finished || received.state() == SessionState.IDLE) return;
		if (snapshot.state() == SessionState.FAILED && received.failure() == null)
			received = received.toBuilder()
					.state(SessionState.FAILED)
					.failure(snapshot.failure())
					.build();

		if (snapshot.equals(received)) return;

		snapshot = received;
		changed.run();

		if (received.failure() != null) log.diagnostic(received.failure(), true);
		if (received.state() == SessionState.STOPPED || received.state() == SessionState.FAILED) launch.stop();
	}

	void enrich(@NotNull ScenarioDescriptor loaded) {
		if (scenario.equals(loaded)) return;

		scenario = loaded;
		changed.run();
	}

	synchronized void stop() {
		if (finished || launch.isStopping()) return;

		userStopped = true;
		if (snapshot.state() != SessionState.FAILED) {
			snapshot = snapshot.toBuilder().state(SessionState.STOPPING).build();
			changed.run();
		}

		launch.stop();
	}

	/**
	 * Fails the environment unless the failure is the cancellation caused by stopping its launch.
	 */
	private void failUnlessStopping(@NotNull Throwable failure) {
		if (!launch.isStopping()) fail(failure);
	}

	private synchronized void fail(Throwable failure) {
		if (finished || snapshot.state() == SessionState.FAILED) return;

		String message = failure.getMessage() == null ? failure.toString() : failure.getMessage();
		snapshot = snapshot.toBuilder().state(SessionState.FAILED).failure(message).build();
		log.diagnostic(message, true);
		changed.run();
		launch.stop();
	}

	private synchronized void complete(ToolingOutcome outcome) {
		if (outcome instanceof ToolingOutcome.Failed failed) fail(failed.cause());
		if (snapshot.state() == SessionState.FAILED) {
			finish(1);
			return;
		}

		if (userStopped && outcome.cleanExit()) {
			snapshot = snapshot.toBuilder().state(SessionState.STOPPED).players(List.of()).build();
			finish(outcome.exitCode());
			return;
		}

		if (userStopped) {
			fail(new IllegalStateException("The environment stopped without confirming complete cleanup. Inspect the console."));
			finish(1);
			return;
		}

		if (snapshot.state() == SessionState.STOPPED) {
			finish(outcome.exitCode());
			return;
		}

		fail(new IllegalStateException("The environment session exited unexpectedly."));
		finish(1);
	}

	synchronized void finish(int exitCode) {
		if (finished) return;

		finished = true;
		log.finish(exitCode);
		changed.run();
	}
}
