package me.whereareiam.anvil.environment.execution.managed.slot;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.execution.managed.process.ManagedProcess;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.util.Map;

/**
 * One planned process of a group: it retains the process's prepared inputs across its generations and hands each
 * start, restart, stop, kill, freeze, thaw and dump to the generations it owns.
 */
@RequiredArgsConstructor
public final class ProcessSlot {
	private final @NotNull ProcessSpec spec;
	private final @NotNull ProcessTarget target;
	private final @NotNull ExecutionPreparation preparation;
	private final @NotNull Map<String, InetSocketAddress> peers;
	private final @NotNull ProcessAddresses addresses;
	private final @NotNull ProcessGenerations generations;

	private @Nullable PreparedProcess prepared;

	/**
	 * Returns the process's name in its scenario.
	 *
	 * @return the process's name
	 */
	public @NotNull String name() {
		return spec.request().name();
	}

	/**
	 * Prepares the process's inputs, which every generation reuses.
	 *
	 * @throws IllegalStateException when the process is already prepared
	 */
	public void prepare() {
		if (prepared != null) throw new IllegalStateException("Process is already prepared: " + name());
		prepared = preparation.prepare(spec, target, peers, addresses);
	}

	/**
	 * Starts a new generation and waits until it is ready, unless the current one is ready.
	 *
	 * @return the ready generation
	 */
	public @NotNull ManagedProcess start() {
		return generations.start(this::requirePrepared);
	}

	/**
	 * Stops the current generation and starts a new one.
	 *
	 * @return the ready new generation
	 */
	public @NotNull ManagedProcess restart() {
		return generations.restart(this::requirePrepared);
	}

	private PreparedProcess requirePrepared() {
		PreparedProcess inputs = prepared;
		if (inputs == null) throw new IllegalStateException("Process is not prepared: " + name());

		return inputs;
	}

	/**
	 * Releases the current generation's launch attachments and stops its process.
	 */
	public void stopGeneration() {
		generations.stop();
	}

	/**
	 * Ends the current generation like {@link #stopGeneration()}, but kills its process without a shutdown sequence.
	 */
	public void killGeneration() {
		generations.kill();
	}

	/**
	 * Checks that the current generation runs, as freezing it needs.
	 *
	 * @throws IllegalStateException when no generation is running
	 */
	public void requireRunning() {
		generations.requireRunning();
	}

	/**
	 * Suspends the current generation while it keeps its connections.
	 */
	public void freezeGeneration() {
		generations.freeze();
	}

	/**
	 * Requires the current generation to be a running JVM that answers.
	 */
	public void requireDumpable() {
		generations.requireDumpable();
	}

	/**
	 * Dumps what the JVM of the current generation holds.
	 *
	 * @param kind what to dump
	 * @return the path of the written file below the workspace
	 */
	public @NotNull String dumpGeneration(@NotNull DumpKind kind) {
		return generations.dump(kind);
	}

	/**
	 * Resumes the current generation when it is frozen.
	 */
	public void thawGeneration() {
		generations.thaw();
	}

	/**
	 * Abandons any start in progress without waiting for the slot, and rejects later starts.
	 */
	public void cancelStart() {
		generations.cancelStart();
	}

	/**
	 * Returns the current generation.
	 *
	 * @return the current generation
	 * @throws IllegalStateException when the process has not started
	 */
	public @NotNull ManagedProcess current() {
		return generations.current();
	}

	/**
	 * Returns the current generation, or null before the process started.
	 *
	 * @return the current generation
	 */
	public @Nullable ManagedProcess currentOrNull() {
		return generations.currentOrNull();
	}

	/**
	 * Releases the current generation's launch attachments, such as its agent connection.
	 */
	public void closeLaunch() {
		generations.closeLaunch();
	}

	/**
	 * Stops the current generation's process, keeping its launch attachments.
	 */
	public void stopProcess() {
		generations.stopProcess();
	}

	/**
	 * Reports whether a generation of the process failed.
	 *
	 * @return whether any generation failed
	 */
	public boolean failed() {
		return generations.failed();
	}

	/**
	 * Finalizes the prepared inputs once every generation ended.
	 *
	 * @param successful whether the run and its cleanup succeeded
	 */
	public void finish(boolean successful) {
		PreparedProcess owned = prepared;
		prepared = null;
		if (owned != null) owned.finish(successful);
	}
}
