package me.whereareiam.anvil.environment.execution.managed;

import lombok.experimental.Delegate;
import me.whereareiam.anvil.api.process.ProcessGroup;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.extension.ScenarioObserver;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionPlan;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.execution.managed.slot.ProcessGenerations;
import me.whereareiam.anvil.environment.execution.managed.slot.ProcessSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Owns a plan's processes from acquisition through finalization: their execution targets, through
 * {@link ExecutionTargets}, and their prepared inputs and generations, through its {@link ProcessRegistry}. JVMs that
 * join the processes, such as player workers, start through it and end with it.
 */
public final class ManagedProcessGroup implements ProcessGroup {
	private final ExecutionPlan plan;
	private final ExecutionTargets targets;
	private final ExecutionPreparation preparation;
	private final List<List<ProcessSpec>> startupOrder;
	private final @Nullable ScenarioObserver observer;
	@Delegate(types = ScenarioProcesses.class, excludes = CompleteStartup.class)
	private final ProcessRegistry processes = new ProcessRegistry();
	private boolean closed;

	ManagedProcessGroup(
			ExecutionPlan plan,
			Map<String, BoundExecutionProvider> executions,
			ExecutionPreparation preparation,
			List<List<ProcessSpec>> startupOrder,
			@Nullable ScenarioObserver observer
	) {
		this.plan = plan;
		this.targets = new ExecutionTargets(plan, executions);
		this.preparation = preparation;
		this.startupOrder = startupOrder;
		this.observer = observer;
	}

	void prepare() {
		preparation.open();
		ProcessScheduler tasks = new ProcessScheduler(
				plan.processScheduling().parallelism(),
				plan.processScheduling().startupMemoryMegabytes()
		);
		targets.allocate(tasks);

		for (ProcessSpec process : orderedProcesses()) processes.register(slot(process));
		tasks.run(plan.processes(), process -> processes.prepare(process.request().name()));
	}

	private ProcessSlot slot(ProcessSpec process) {
		Map<String, InetSocketAddress> peers = targets.peersOf(process);
		ProcessTarget target = targets.target(process.request().name());
		ProcessGenerations generations = new ProcessGenerations(process, target, plan.processTimeouts(), observer);

		return new ProcessSlot(process, target, preparation, peers, targets.addressesOf(process, peers), generations);
	}

	/**
	 * Starts a JVM beside the plan's servers and proxies, in the environment they run in.
	 *
	 * @param launch class path, main class, arguments and minimum Java version
	 * @return the started JVM, which ends with this group at the latest
	 * @throws IOException when it cannot be started
	 * @throws IllegalStateException when the environment runs an older Java than the launch needs, or is closed
	 */
	public @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		return targets.launch(launch);
	}

	/**
	 * Returns where a JVM of {@link #launch} reaches a process's game listener.
	 *
	 * @param name name of a process of the plan or of a running peer it was given
	 * @return address inside the environment both share, or else the process's host address
	 * @throws NoSuchElementException when there is no such process
	 */
	public @NotNull InetSocketAddress workerAddress(@NotNull String name) {
		return targets.workerAddress(name);
	}

	@Override
	public void startAll() {
		synchronized (this) {
			if (closed) throw new IllegalStateException("Cannot start a finalized process group");
		}
		ProcessScheduler tasks = new ProcessScheduler(
				plan.processScheduling().parallelism(),
				plan.processScheduling().startupMemoryMegabytes()
		);
		for (List<ProcessSpec> layer : startupOrder)
			tasks.start(layer, process -> processes.start(process.request().name()));
	}

	@Override
	public void finish(boolean successful) {
		// Checked before any teardown or the monitor, so a rejected call leaves the group intact.
		processes.rejectNestedChange("finish the process group");
		finishOwned(successful);
	}

	private synchronized void finishOwned(boolean successful) {
		if (closed) return;
		closed = true;

		FirstFailure failures = new FirstFailure();
		failures.attempt(() -> processes.stop(startupOrder.stream()
				.map(layer -> layer.stream().map(process -> process.request().name()).toList()).toList()));
		targets.close(orderedProcesses(), failures);

		failures.attempt(() -> processes.finish(successful && !failures.happened()));
		failures.attempt(() -> preparation.finish(successful && !processes.failed() && !failures.happened()));
		failures.rethrow();
	}

	private List<ProcessSpec> orderedProcesses() {
		return startupOrder.stream().flatMap(List::stream).toList();
	}

	private interface CompleteStartup {
		void startAll();
	}

}
