package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.process.ProcessGroup;
import me.whereareiam.anvil.api.scenario.ScenarioObserver;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionPlan;
import me.whereareiam.anvil.environment.execution.api.model.process.ProcessSpec;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Executes prepared process plans with explicit input and generation lifecycle ownership.
 */
public final class ManagedProcessService {
	private final Map<String, BoundExecutionProvider> executions;

	public ManagedProcessService(@NotNull Map<String, BoundExecutionProvider> executions) {
		this.executions = Map.copyOf(executions);
	}

	/**
	 * Starts every process in dependency order and transfers the completed group to its caller.
	 * Invalid plans fail before preparation is opened; partial startup releases all acquired owners.
	 *
	 * @param plan execution-owned values and selected provider
	 * @param preparation preparation and finalization of inputs and launch attachments
	 * @return caller-owned running group
	 */
	public @NotNull ProcessGroup start(@NotNull ExecutionPlan plan, @NotNull ExecutionPreparation preparation) {
		ProcessGroup group = prepare(plan, preparation, null);
		try {
			group.startAll();
			return group;
		} catch (RuntimeException | Error failure) {
			try { group.finish(false); }
			catch (RuntimeException | Error cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
			throw failure;
		}
	}

	/**
	 * Allocates the complete topology and prepares every input without launching a process.
	 *
	 * @param plan validated execution requirements
	 * @param preparation owned input and launch preparation
	 * @param observer optional borrowed-generation observer
	 * @return owned prepared process group
	 */
	public @NotNull ProcessGroup prepare(
			@NotNull ExecutionPlan plan,
			@NotNull ExecutionPreparation preparation,
			@Nullable ScenarioObserver observer
	) {
		Map<String, BoundExecutionProvider> used = new LinkedHashMap<>();
		used.put(plan.executionProviderId(), provider(plan.executionProviderId()));
		for (ProcessSpec process : plan.processes())
			if (process.executionProviderId() != null)
				used.put(process.executionProviderId(), provider(process.executionProviderId()));
		List<List<ProcessSpec>> order = startupOrder(plan);
		ManagedProcessGroup group = new ManagedProcessGroup(plan, used, preparation, order, observer);
		try {
			group.prepare();
			return group;
		} catch (RuntimeException | Error failure) {
			try {
				group.finish(false);
			} catch (RuntimeException | Error cleanup) {
				if (cleanup != failure) failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}

	/**
	 * Returns whether processes of one execution provider see a game connection's own source address.
	 *
	 * @param executionProviderId selected execution provider
	 * @return whether the provider preserves client addresses
	 * @throws IllegalArgumentException when no such provider is installed
	 */
	public boolean preservesClientAddress(@NotNull String executionProviderId) {
		return provider(executionProviderId).preservesClientAddress();
	}

	/**
	 * Returns whether processes of one execution provider reach processes started for another scenario.
	 *
	 * @param executionProviderId selected execution provider
	 * @return whether the provider connects separate execution environments
	 * @throws IllegalArgumentException when no such provider is installed
	 */
	public boolean connectsEnvironments(@NotNull String executionProviderId) {
		return provider(executionProviderId).connectsEnvironments();
	}

	private BoundExecutionProvider provider(String executionProviderId) {
		BoundExecutionProvider execution = executions.get(executionProviderId);
		if (execution == null)
			throw new IllegalArgumentException("No execution provider '" + executionProviderId + "'. Available: "
					+ new TreeSet<>(executions.keySet()));

		return execution;
	}

	private List<List<ProcessSpec>> startupOrder(ExecutionPlan plan) {
		checkLimits(plan);

		return layers(processesByName(plan));
	}

	private static void checkLimits(ExecutionPlan plan) {
		var scheduling = plan.processScheduling();
		if (scheduling.parallelism() == null || scheduling.startupMemoryMegabytes() == null
				|| scheduling.parallelism() < 1 || scheduling.startupMemoryMegabytes() < 1)
			throw new IllegalArgumentException("Process scheduling limits must be resolved and positive");

		var timeouts = plan.processTimeouts();
		if (!positive(timeouts.startup()) || !positive(timeouts.shutdown()))
			throw new IllegalArgumentException("Process timeouts must be resolved and positive");
	}

	private static boolean positive(@Nullable Duration duration) {
		return duration != null && !duration.isNegative() && !duration.isZero();
	}

	/**
	 * Returns the plan's processes by name, refusing a duplicate, a process without memory, a process also supplied
	 * as a running peer and a dependency on a process the plan does not hold.
	 */
	private static Map<String, ProcessSpec> processesByName(ExecutionPlan plan) {
		Map<String, ProcessSpec> processes = new LinkedHashMap<>();
		for (ProcessSpec process : plan.processes()) {
			String name = process.request().name();
			if (processes.putIfAbsent(name, process) != null) throw new IllegalArgumentException("Duplicate process: " + name);
			if (process.memoryMegabytes() < 1) throw new IllegalArgumentException("Process memory must be positive: " + name);
		}
		for (String peer : plan.peers().keySet())
			if (processes.containsKey(peer))
				throw new IllegalArgumentException("Process '" + peer + "' is both planned and supplied as a running peer");
		for (ProcessSpec process : processes.values())
			if (!processes.keySet().containsAll(process.dependencies()))
				throw new IllegalArgumentException("Unknown startup dependency for process '" + process.request().name() + "'");

		return processes;
	}

	/**
	 * Orders processes into startup layers, each holding the processes whose dependencies earlier layers start.
	 */
	private static List<List<ProcessSpec>> layers(Map<String, ProcessSpec> remaining) {
		Set<String> started = new HashSet<>();
		List<List<ProcessSpec>> order = new ArrayList<>();
		while (!remaining.isEmpty()) {
			List<ProcessSpec> ready = remaining.values().stream()
					.filter(process -> started.containsAll(process.dependencies())).toList();
			if (ready.isEmpty()) throw new IllegalArgumentException("Cyclic process startup dependencies: " + remaining.keySet());

			order.add(ready);
			for (ProcessSpec process : ready) {
				String name = process.request().name();
				remaining.remove(name);
				started.add(name);
			}
		}

		return List.copyOf(order);
	}
}
