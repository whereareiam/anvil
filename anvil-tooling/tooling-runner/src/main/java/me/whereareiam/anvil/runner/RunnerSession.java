package me.whereareiam.anvil.runner;

import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.runner.extension.ToolingExtensionRegistry;
import me.whereareiam.anvil.runner.scenario.ScenarioRepository;
import me.whereareiam.anvil.runner.session.ScenarioRun;
import me.whereareiam.anvil.runner.session.SessionProjection;
import me.whereareiam.anvil.tooling.api.ToolingSession;
import me.whereareiam.anvil.tooling.api.model.LogEvent;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionRequest;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import me.whereareiam.anvil.tooling.extension.api.ToolingRegistry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Owns an engine and its replaceable foreground environment for terminal and IDE clients.
 * Mutations are serialized; snapshots remain readable during blocking startup and cleanup.
 */
public final class RunnerSession implements ToolingSession {

	private final ToolingRegistry extensions;
	private final ScenarioRepository scenarios;
	private final ReentrantLock lifecycle = new ReentrantLock();
	private final SessionProjection projection;
	private final ScenarioRun run;
	private boolean closed;

	/**
	 * Retains a lazy engine factory and definitions previously evaluated on the consumer classpath.
	 *
	 * @param engineFactory creates the engine at the first start; this owner closes the result
	 * @param definitions binary names of registered definition classes; an empty list selects every registered one
	 */
	public RunnerSession(
			@NotNull Supplier<ScenarioEngine> engineFactory,
			@NotNull List<String> definitions
	) {
		this(engineFactory, ScenarioRepository.load(definitions), ToolingExtensionRegistry.discover());
	}

	/**
	 * Creates a session from a repository supplied by an embedding host or test.
	 *
	 * @param engineFactory creates the owned engine on first start
	 * @param scenarios evaluated definition repository
	 */
	public RunnerSession(
			@NotNull Supplier<ScenarioEngine> engineFactory,
			@NotNull ScenarioRepository scenarios
	) {
		this(engineFactory, scenarios, ToolingExtensionRegistry.discover());
	}

	/**
	 * Creates a session with an explicitly supplied tooling registry. This is the embedding and
	 * testing seam for hosts that discover or compose tooling contributions themselves.
	 *
	 * @param engineFactory creates the owned engine on first start
	 * @param scenarios evaluated definition repository
	 * @param extensions registry resolving actions and observations for active contexts
	 */
	public RunnerSession(
			@NotNull Supplier<ScenarioEngine> engineFactory,
			@NotNull ScenarioRepository scenarios,
			@NotNull ToolingRegistry extensions
	) {
		this.scenarios = scenarios;
		this.extensions = extensions;
		this.projection = new SessionProjection(extensions);
		this.run = new ScenarioRun(engineFactory, projection);
	}

	@Override
	public @NotNull List<ScenarioDescriptor> scenarios() {
		return scenarios.scenarios();
	}

	@Override
	public void start(@NotNull String definition, @Nullable String process) {
		lifecycle.lock();
		try {
			ensureOpen();
			// The process only narrows the start; it never selects a scenario.
			ScenarioRepository.Entry selected = scenarios.require(definition);
			if (process != null) requireDeclaredProcess(selected.scenario(), process);
			run.start(selected, process);

			// Projecting the snapshot is not part of the lifecycle; its failures must not finalize the environment.
			run.refresh();
		} finally {
			lifecycle.unlock();
		}
	}

	@Override
	public void startAll() {
		mutateProcesses(null, SessionState.STARTING, current -> {
			current.start();
			projection.completeSetup();
		});
	}

	@Override
	public void startProcess(@NotNull String process) {
		mutateProcesses(process, SessionState.STARTING, current -> current.processes().start(process));
	}

	@Override
	public void stopProcess(@NotNull String process) {
		mutateProcesses(process, SessionState.RUNNING, current -> current.processes().stop(process));
	}

	private void mutateProcesses(@Nullable String process, SessionState progress, Consumer<ScenarioContext> action) {
		lifecycle.lock();
		try {
			ScenarioContext current = requireRunning();
			if (process != null) requireDeclaredProcess(current.definition(), process);
			projection.state(progress);
			run.abandoningOnFailure(current, () -> {
				action.accept(current);
				projection.state(SessionState.RUNNING);
			});

			run.refresh();
		} finally {
			lifecycle.unlock();
		}
	}

	private static void requireDeclaredProcess(AnvilScenario definition, String process) {
		if (Stream.concat(definition.servers().stream(), definition.proxies().stream())
				.noneMatch(candidate -> candidate.name().equals(process)))
			throw new NoSuchElementException("Unknown process: " + process);
	}

	@Override
	public @NotNull SessionSnapshot snapshot() {
		if (!lifecycle.tryLock()) return projection.snapshot();
		try {
			run.refresh();
			return projection.snapshot();
		} finally {
			lifecycle.unlock();
		}
	}

	@Override
	public void console(@NotNull String process, @NotNull String command) {
		validateText(command);
		lifecycle.lock();
		try {
			RunningProcess target = requireRunning().processes().get(process);
			if (target.state() != ProcessState.READY) throw new IllegalStateException("Process is not ready: " + process);
			target.console().sendCommand(command);
		} finally {
			lifecycle.unlock();
		}
	}

	@Override
	public @NotNull ActionResult invoke(@NotNull ActionRequest request) {
		lifecycle.lock();
		try {
			ScenarioContext current = requireRunning();
			if (!request.sessionId().equals(projection.latest().sessionId()))
				throw new IllegalStateException("Action belongs to a different environment");
			ActionResult result = extensions.invoke(current, request);
			run.refresh();
			return result;
		} finally {
			lifecycle.unlock();
		}
	}

	@Override
	public void restartProcess(@NotNull String process) {
		lifecycle.lock();
		try {
			ScenarioContext current = requireRunning();
			current.processes().get(process);
			run.abandoningOnFailure(current, () -> current.processes().restart(process));

			run.refresh();
		} finally {
			lifecycle.unlock();
		}
	}

	/**
	 * Returns retained tail output without consuming the event stream.
	 *
	 * @param process stable process name
	 * @param maximumLines tail limit
	 * @return captured output
	 */
	public @NotNull List<String> logs(@NotNull String process, int maximumLines) {
		lifecycle.lock();
		try { return projection.console().tail(process, maximumLines); }
		finally { lifecycle.unlock(); }
	}

	@Override
	public @NotNull List<LogEvent> drainLogs() { return projection.console().drain(); }

	@Override
	public void stop() {
		lifecycle.lock();
		try {
			run.stop();
		} finally {
			lifecycle.unlock();
		}
	}

	@Override
	public void close() {
		lifecycle.lock();
		try {
			if (closed) return;
			closed = true;
			run.close();
		} finally {
			lifecycle.unlock();
		}
	}

	private ScenarioContext requireRunning() {
		ensureOpen();
		return run.running();
	}

	private void ensureOpen() {
		if (closed) throw new IllegalStateException("Tooling session is closed");
	}

	private static void validateText(String text) {
		if (text.isBlank() || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0)
			throw new IllegalArgumentException("Supply exactly one non-blank command or message");
	}

}
