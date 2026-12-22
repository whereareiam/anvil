package me.whereareiam.anvil.integration.intellij.scenario.environment;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.scenario.ChangeListeners;
import me.whereareiam.anvil.integration.intellij.scenario.environment.model.EnvironmentState;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLog;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioSource;
import me.whereareiam.anvil.tooling.api.scenario.model.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Stable handle for one scenario execution and its output, retained after the environment stops.
 * <p>
 * The session is bound to one tooling launch for its whole life. {@link #getState()} says what is possible now and
 * {@link #getCommands()} asks for it. Disposing the session releases its output and requests cleanup while its
 * environment is still active; a newer session is never affected.
 */
@Getter
public final class EnvironmentSession implements Disposable {
	/**
	 * Stable IDE identity, allocated before preparation starts.
	 */
	private final @NotNull String id = UUID.randomUUID().toString();

	/**
	 * The IntelliJ project that owns this session.
	 */
	private final @NotNull Project ideProject;

	/**
	 * Retained preparation, process, and cleanup output.
	 */
	private final @NotNull SessionLog log = new SessionLog();

	/**
	 * What can be asked of the running environment.
	 */
	private final @NotNull EnvironmentCommands commands;

	/**
	 * Action inputs entered and not sent yet.
	 */
	private final @NotNull ActionDrafts drafts = new ActionDrafts();

	@Getter(AccessLevel.PACKAGE)
	private final @NotNull EnvironmentExecution execution;

	@Getter(AccessLevel.NONE)
	private final @NotNull ChangeListeners listeners = new ChangeListeners();

	@Getter(AccessLevel.NONE)
	private volatile boolean disposed;

	EnvironmentSession(
			@NotNull Project ideProject,
			@NotNull ToolingLaunch launch,
			@NotNull ScenarioDescriptor scenario,
			@Nullable String process,
			@NotNull Runnable onChange
	) {
		this.ideProject = ideProject;
		execution = new EnvironmentExecution(launch, scenario, process, log, () -> {
			changed();
			onChange.run();
		});
		commands = new EnvironmentCommands(launch, execution, log, this::changed);
	}

	void start() {
		// Delivery must outlive this handle: a Run console attached to the log keeps reading after the tab closes.
		execution.start(ideProject);
	}

	/**
	 * Returns the scenario source this session was prepared from.
	 */
	public @NotNull ScenarioSource getSource() {
		return execution.source();
	}

	/**
	 * Returns the selected scenario, enriched once a cold launch has loaded the source's scenarios.
	 */
	public @NotNull ScenarioDescriptor getScenario() {
		return execution.getScenario();
	}

	/**
	 * Returns the environment's current state, retained after completion.
	 */
	public @NotNull EnvironmentState getState() {
		// Read before the snapshot: an environment ends after its last snapshot, so an active state is never too late.
		boolean active = execution.isActive();

		return EnvironmentState.builder()
				.scenario(execution.getScenario())
				.snapshot(execution.getSnapshot())
				.active(active)
				.rebuilding(commands.isRebuilding())
				.build();
	}

	/**
	 * Reports whether preparation, execution, or cleanup is still active.
	 */
	public boolean isActive() {
		return execution.isActive();
	}

	/**
	 * Reports whether this session executes the given scenario of the given source.
	 */
	public boolean runs(@NotNull ScenarioSource source, @NotNull ScenarioDescriptor scenario) {
		return getSource().getId().equals(source.getId()) && getScenario().definition().equals(scenario.definition());
	}

	/**
	 * Requests cleanup of this session without affecting a newer session.
	 */
	public void stop() {
		execution.stop();
	}

	/**
	 * Calls the listener on the IDE event thread after each change, until the subscriber is disposed.
	 */
	public void subscribe(@NotNull Runnable listener, @NotNull Disposable subscriber) {
		listeners.add(listener, subscriber);
	}

	private void changed() {
		if (disposed || ideProject.isDisposed()) return;

		listeners.notifyLater(() -> !disposed && !ideProject.isDisposed());
	}

	/**
	 * Stops this session and releases its retained output.
	 */
	@Override
	public synchronized void dispose() {
		disposed = true;
		listeners.clear();
		drafts.close();
		stop();
		log.releaseHistory();
	}
}
