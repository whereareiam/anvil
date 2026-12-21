package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.api.process.type.RunningProxy;
import me.whereareiam.anvil.api.process.type.RunningServer;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Owns a run's prepared process collection, current-generation access, and process finalization.
 * The scenario session synchronizes on this owner when closing players before the process group.
 */
public final class ProcessRegistry {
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
		FirstFailure.undoing(this::markFailed, () -> require(name).prepare());
	}

	public @NotNull RunningProcess start(@NotNull String name) {
		return mutate(name, process -> { }, ProcessSlot::start);
	}

	public void stop(@NotNull String name) {
		change(name, process -> { }, process -> {
			if (process.currentOrNull() != null) process.stopGeneration();
		});
	}

	public void kill(@NotNull String name) {
		change(name, process -> { }, process -> {
			if (process.currentOrNull() != null) process.killGeneration();
		});
	}

	public void freeze(@NotNull String name) {
		change(name, ProcessSlot::requireRunning, ProcessSlot::freezeGeneration);
	}

	public void thaw(@NotNull String name) {
		change(name, process -> { }, ProcessSlot::thawGeneration);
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
			ProcessSlot process = admit(name, precondition);
			return FirstFailure.undoing(this::markFailed, () -> action.apply(process));
		} finally {
			lifecycle.readLock().unlock();
		}
	}

	/**
	 * Applies a lifecycle action without a result to one process, like {@link #mutate}.
	 */
	private void change(
			@NotNull String name,
			@NotNull Consumer<ProcessSlot> precondition,
			@NotNull Consumer<ProcessSlot> action
	) {
		enterChange();
		try {
			ProcessSlot process = admit(name, precondition);
			FirstFailure.undoing(this::markFailed, () -> action.accept(process));
		} finally {
			lifecycle.readLock().unlock();
		}
	}

	/**
	 * Takes the read lock a process change holds, refusing a nested change and a change while finishing.
	 */
	private void enterChange() {
		rejectNestedChange("change processes");
		if (stopping) throw new IllegalStateException("Cannot change processes while the scenario is finishing");

		lifecycle.readLock().lock();
	}

	private ProcessSlot admit(String name, Consumer<ProcessSlot> precondition) {
		if (closed) throw new IllegalStateException("Cannot change processes after scenario cleanup");

		ProcessSlot process = require(name);
		precondition.accept(process);
		recordFailures();

		return process;
	}

	private void markFailed() {
		failed = true;
	}

	public synchronized @NotNull Collection<RunningProcess> all() {
		return processes.values().stream()
				.map(ProcessSlot::currentOrNull)
				.filter(Objects::nonNull)
				.map(RunningProcess.class::cast)
				.toList();
	}

	public synchronized @NotNull RunningProcess get(@NotNull String name) {
		return require(name).current();
	}

	public synchronized @NotNull Collection<RunningServer> servers() {
		return processes.values().stream()
				.map(ProcessSlot::currentOrNull)
				.filter(RunningServer.class::isInstance)
				.map(RunningServer.class::cast)
				.toList();
	}

	public synchronized @NotNull RunningServer server(@NotNull String name) {
		RunningProcess process = get(name);
		if (!(process instanceof RunningServer server))
			throw new IllegalArgumentException("Process '" + name + "' is not a Minecraft server");

		return server;
	}

	public synchronized @NotNull Collection<RunningProxy> proxies() {
		return processes.values().stream()
				.map(ProcessSlot::currentOrNull)
				.filter(RunningProxy.class::isInstance)
				.map(RunningProxy.class::cast)
				.toList();
	}

	public synchronized @NotNull RunningProxy proxy(@NotNull String name) {
		RunningProcess process = get(name);
		if (!(process instanceof RunningProxy proxy)) throw new IllegalArgumentException("Process '" + name + "' is not a Minecraft proxy");

		return proxy;
	}

	public synchronized @NotNull Collection<RunningContainer> containers() {
		return processes.values().stream()
				.map(ProcessSlot::currentOrNull)
				.filter(RunningContainer.class::isInstance)
				.map(RunningContainer.class::cast)
				.toList();
	}

	public synchronized @NotNull RunningContainer container(@NotNull String name) {
		RunningProcess process = get(name);
		if (!(process instanceof RunningContainer container))
			throw new IllegalArgumentException("Process '" + name + "' is not a container");

		return container;
	}

	public @NotNull RunningProcess restart(@NotNull String name) {
		return mutate(name, process -> {
			if (process.currentOrNull() == null) throw new IllegalStateException("Process has not started: " + name);
		}, ProcessSlot::restart);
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
			stopTogether(layer.reversed().stream().map(processes::get).filter(Objects::nonNull).toList(), failures);
		report(failures);
	}

	/**
	 * Stops independent processes at once and waits for all of them, so one slow shutdown does not delay the others.
	 */
	private void stopTogether(List<ProcessSlot> layer, FirstFailure failures) {
		if (layer.size() < 2) {
			layer.forEach(process -> failures.attempt(process::stopProcess));
			return;
		}

		try (ExecutorService executor = Executors.newFixedThreadPool(layer.size())) {
			for (ProcessSlot process : layer)
				executor.execute(() -> failures.attempt(process::stopProcess));
		}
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
		List<ProcessSlot> reverse = new ArrayList<>(processes.values()).reversed();
		reverse.forEach(process -> failures.attempt(() -> process.finish(successful && !failed && !failures.happened())));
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
}
