package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.api.process.type.RunningProxy;
import me.whereareiam.anvil.api.process.type.RunningServer;
import me.whereareiam.anvil.environment.execution.managed.slot.ProcessSlot;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Owns a run's prepared process collection, current-generation access, and process finalization.
 * The scenario session synchronizes on this owner when closing players before the process group.
 */
public final class ProcessRegistry {
	private static final Kind<RunningServer> SERVER = new Kind<>(RunningServer.class, "a Minecraft server");
	private static final Kind<RunningProxy> PROXY = new Kind<>(RunningProxy.class, "a Minecraft proxy");
	private static final Kind<RunningContainer> CONTAINER = new Kind<>(RunningContainer.class, "a container");

	private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock();
	private final Map<String, ProcessSlot> processes = new LinkedHashMap<>();
	private volatile boolean failed;
	private volatile boolean stopping;
	private boolean closed;
	private boolean finalized;

	/**
	 * Takes ownership before preparation so a failed launch can be finalized with the group.
	 *
	 * @param process prepared process inputs
	 */
	public synchronized void register(@NotNull ProcessSlot process) {
		if (closed) throw new IllegalStateException("Cannot add a process after scenario cleanup");
		if (processes.putIfAbsent(process.name(), process) != null)
			throw new IllegalArgumentException("Duplicate process: " + process.name());
	}

	public void prepare(@NotNull String name) {
		FirstFailure.undoing(() -> failed = true, () -> require(name).prepare());
	}

	public @NotNull RunningProcess start(@NotNull String name) {
		return mutate(name, process -> { }, ProcessSlot::start);
	}

	public void stop(@NotNull String name) {
		change(name, process -> { }, ProcessSlot::stopGeneration);
	}

	public void kill(@NotNull String name) {
		change(name, process -> { }, ProcessSlot::killGeneration);
	}

	public void freeze(@NotNull String name) {
		change(name, ProcessSlot::requireRunning, ProcessSlot::freezeGeneration);
	}

	public void thaw(@NotNull String name) {
		change(name, process -> { }, ProcessSlot::thawGeneration);
	}

	public @NotNull String dump(@NotNull String name, @NotNull DumpKind kind) {
		return mutate(name, ProcessSlot::requireDumpable, process -> process.dumpGeneration(kind));
	}

	/**
	 * Applies a lifecycle action that yields the process's generation to one process. Caller mistakes, such as an
	 * unknown name or a violated precondition, are reported without failing the run; failures of the action itself
	 * fail it.
	 */
	private <T> @NotNull T mutate(
			@NotNull String name,
			@NotNull Consumer<ProcessSlot> precondition,
			@NotNull Function<ProcessSlot, T> action
	) {
		enterChange();
		try {
			if (closed) throw new IllegalStateException("Cannot change processes after scenario cleanup");

			ProcessSlot process = require(name);
			precondition.accept(process);
			recordFailures();
			return FirstFailure.undoing(() -> failed = true, () -> action.apply(process));
		} finally {
			lifecycle.readLock().unlock();
		}
	}

	/**
	 * Applies a lifecycle action without a result to one process, like {@link #mutate}.
	 */
	private void change(@NotNull String name, @NotNull Consumer<ProcessSlot> precondition, @NotNull Consumer<ProcessSlot> action) {
		mutate(name, precondition, process -> {
			action.accept(process);
			return process;
		});
	}

	/**
	 * Takes the read lock a process change holds, refusing a nested change and a change while finishing.
	 */
	private void enterChange() {
		rejectNestedChange("change processes");
		if (stopping) throw new IllegalStateException("Cannot change processes while the scenario is finishing");

		lifecycle.readLock().lock();
	}

	public synchronized @NotNull Collection<RunningProcess> all() {
		return ofType(RunningProcess.class);
	}

	public synchronized @NotNull RunningProcess get(@NotNull String name) {
		return require(name).current();
	}

	public synchronized @NotNull Collection<RunningServer> servers() {
		return ofType(SERVER.type());
	}

	public synchronized @NotNull RunningServer server(@NotNull String name) {
		return one(name, SERVER);
	}

	public synchronized @NotNull Collection<RunningProxy> proxies() {
		return ofType(PROXY.type());
	}

	public synchronized @NotNull RunningProxy proxy(@NotNull String name) {
		return one(name, PROXY);
	}

	public synchronized @NotNull Collection<RunningContainer> containers() {
		return ofType(CONTAINER.type());
	}

	public synchronized @NotNull RunningContainer container(@NotNull String name) {
		return one(name, CONTAINER);
	}

	/**
	 * Returns the current generations of the started processes that are of one kind.
	 */
	private <P extends RunningProcess> List<P> ofType(Class<P> type) {
		return processes.values().stream()
				.map(ProcessSlot::currentOrNull)
				.filter(type::isInstance)
				.map(type::cast)
				.toList();
	}

	/**
	 * Returns the current generation of one process, refusing a process of another kind.
	 */
	private <P extends RunningProcess> P one(String name, Kind<P> kind) {
		RunningProcess process = get(name);
		if (!kind.type().isInstance(process)) throw new IllegalArgumentException("Process '" + name + "' is not " + kind.description());

		return kind.type().cast(process);
	}

	public @NotNull RunningProcess restart(@NotNull String name) {
		return mutate(name, ProcessSlot::current, ProcessSlot::restart);
	}

	/**
	 * Reports whether startup, restart, or cleanup has failed.
	 *
	 * @return whether this collection prevents successful run finalization
	 */
	public synchronized boolean failed() {
		recordFailures();
		return failed;
	}

	private void recordFailures() {
		if (processes.values().stream().anyMatch(ProcessSlot::failed)) failed = true;
	}

	/**
	 * Rejects an action requested by a thread that is itself starting or changing a process, such as a
	 * process observer. Such an action would wait for the change that is running it.
	 *
	 * @param action description of the rejected action, such as "finish the process group"
	 * @throws IllegalStateException when the current thread is inside a process change
	 */
	public void rejectNestedChange(@NotNull String action) {
		if (lifecycle.getReadHoldCount() > 0)
			throw new IllegalStateException("Cannot " + action + " while this thread is starting or changing a process");
	}

	/**
	 * Closes launch attachments and JVMs, retaining workspaces until execution resources are released.
	 * Processes stop in reverse startup order; those that started together stop together.
	 *
	 * @param startupLayers names of the registered processes, grouped by the layer they start in
	 */
	public void stop(@NotNull List<List<String>> startupLayers) {
		rejectNestedChange("stop processes");
		// Starts in progress hold the read lock until readiness; cancel them instead of waiting.
		stopping = true;
		slots().forEach(ProcessSlot::cancelStart);
		lifecycle.writeLock().lock();

		try {
			stopAll(startupLayers);
		} finally {
			lifecycle.writeLock().unlock();
		}
	}

	private synchronized List<ProcessSlot> slots() {
		return List.copyOf(processes.values());
	}

	private void stopAll(List<List<String>> startupLayers) {
		if (closed) return;
		recordFailures();
		closed = true;

		FirstFailure failures = new FirstFailure();
		processes.values().forEach(process -> failures.attempt(process::closeLaunch));
		for (List<String> layer : startupLayers.reversed())
			// A failed preparation stops before every planned process was registered.
			ProcessScheduler.together(layer.reversed().stream().map(processes::get).filter(Objects::nonNull).toList(),
					ProcessSlot::stopProcess, failures);
		report(failures);
	}

	/**
	 * Finalizes workspaces after every execution target and the execution session were released.
	 *
	 * @param successful whether scenario execution and execution-resource cleanup succeeded
	 */
	public synchronized void finish(boolean successful) {
		if (finalized) return;
		if (!closed) throw new IllegalStateException("Processes must stop before finalizing their workspaces");

		recordFailures();
		finalized = true;

		FirstFailure failures = new FirstFailure();
		new ArrayList<>(processes.values()).reversed()
				.forEach(process -> failures.attempt(() -> process.finish(successful && !failed && !failures.happened())));
		report(failures);
	}

	private void report(FirstFailure failures) {
		if (failures.happened()) failed = true;
		failures.rethrow();
	}

	private ProcessSlot require(String name) {
		ProcessSlot process = processes.get(name);
		if (process == null) throw new NoSuchElementException("Unknown process '" + name + "'. Available: " + processes.keySet());

		return process;
	}

	/**
	 * A kind of process the typed lookups find, with how a refusal names it, such as "a Minecraft server".
	 */
	private record Kind<P extends RunningProcess>(Class<P> type, String description) { }
}
