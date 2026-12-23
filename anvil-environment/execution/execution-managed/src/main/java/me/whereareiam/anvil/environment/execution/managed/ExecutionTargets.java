package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionPlan;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns a plan's execution sessions, one per execution provider in use, and the target each process runs at, and
 * says where each process reaches the others.
 */
final class ExecutionTargets {
	private final ExecutionPlan plan;
	/**
	 * The execution providers the plan's processes run with, by identifier.
	 */
	private final Map<String, BoundExecutionProvider> executions;
	private final Map<String, ProcessTarget> targets = new ConcurrentHashMap<>();
	/**
	 * The open session of each execution provider in use, in the order they opened.
	 */
	private final Map<String, ExecutionSession> sessions = new LinkedHashMap<>();

	ExecutionTargets(@NotNull ExecutionPlan plan, @NotNull Map<String, BoundExecutionProvider> executions) {
		this.plan = plan;
		this.executions = Map.copyOf(executions);
	}

	/**
	 * Opens the session of the plan's own execution provider, which runs its servers and proxies and the workers that
	 * join them, and of every other one its processes use, then allocates every process's target.
	 *
	 * @param tasks bounds the concurrent allocations
	 */
	void allocate(@NotNull ProcessScheduler tasks) {
		sessions.put(plan.executionProviderId(), executions.get(plan.executionProviderId()).open(plan.context()));
		for (ProcessSpec process : plan.processes())
			sessions.computeIfAbsent(executionOf(process), id -> executions.get(id).open(plan.context()));

		tasks.run(plan.processes(), process -> {
			ProcessTarget target = sessions.get(executionOf(process)).prepare(process.request());
			targets.put(process.request().name(), target);
		});
	}

	@NotNull ProcessTarget target(@NotNull String name) {
		return targets.get(name);
	}

	/**
	 * Starts a JVM in the session of the plan's own execution provider.
	 */
	@NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		return sessions.get(plan.executionProviderId()).launch(launch);
	}

	/**
	 * Returns where a JVM of {@link #launch} reaches a process: inside their environment when the plan's own execution
	 * provider runs it, else at its host address, together with the running peers outside the plan.
	 */
	@NotNull InetSocketAddress workerAddress(@NotNull String name) {
		InetSocketAddress peer = plan.peers().get(name);
		if (peer != null) return peer;

		ProcessSpec process = plan.processes().stream()
				.filter(planned -> planned.request().name().equals(name)).findFirst()
				.orElseThrow(() -> new NoSuchElementException("No process '" + name + "' in this group"));
		ProcessTarget target = targets.get(name);

		return executionOf(process).equals(plan.executionProviderId()) ? target.peerAddress() : target.address();
	}

	/**
	 * Returns where a process reaches each other process: inside their environment when both run in the same
	 * execution session, else at the other's host address, together with the running peers outside the plan.
	 */
	@NotNull Map<String, InetSocketAddress> peersOf(@NotNull ProcessSpec reader) {
		Map<String, InetSocketAddress> peers = new LinkedHashMap<>(plan.peers());
		for (ProcessSpec process : plan.processes()) {
			ProcessTarget target = targets.get(process.request().name());
			peers.put(process.request().name(), sameSession(reader, process) ? target.peerAddress() : target.address());
		}

		return Map.copyOf(peers);
	}

	@NotNull ProcessAddresses addressesOf(@NotNull ProcessSpec reader, @NotNull Map<String, InetSocketAddress> peers) {
		Map<String, Map<String, InetSocketAddress>> listeners = new LinkedHashMap<>();
		for (ProcessSpec process : plan.processes()) {
			ProcessTarget target = targets.get(process.request().name());
			listeners.put(process.request().name(), sameSession(reader, process) ? target.peerListeners() : target.listeners());
		}

		return ProcessAddresses.of(peers, listeners);
	}

	/**
	 * Closes every allocated target in reverse startup order, then every session in reverse opening order.
	 *
	 * @param startupOrder the plan's processes in startup order
	 * @param failures     keeps each failure while every resource is attempted
	 */
	void close(@NotNull List<ProcessSpec> startupOrder, @NotNull FirstFailure failures) {
		for (ProcessSpec process : startupOrder.reversed()) {
			ProcessTarget target = targets.remove(process.request().name());
			if (target != null) failures.attempt(target::close);
		}
		for (ExecutionSession session : List.copyOf(sessions.values()).reversed()) failures.attempt(session::close);
	}

	private boolean sameSession(ProcessSpec reader, ProcessSpec process) {
		return executionOf(reader).equals(executionOf(process));
	}

	private String executionOf(ProcessSpec process) {
		return process.executionProviderId() == null ? plan.executionProviderId() : process.executionProviderId();
	}
}
