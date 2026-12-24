package me.whereareiam.anvil.environment.execution.managed.process;

import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.ProcessConsole;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.managed.process.console.ManagedProcessConsole;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Supervises the lifecycle of one Minecraft server, proxy or container process generation: it is the generation's
 * {@link RunningProcess} view and hands its start to {@link ProcessStartup} and its end to {@link ProcessShutdown}.
 * Command I/O and output capture are owned by its console.
 */
public abstract class ManagedProcess implements RunningProcess {
	private final ManagedProcessIdentity identity;
	private final UUID executionId = UUID.randomUUID();
	private final ManagedProcessConsole console;
	private final GenerationState generation = new GenerationState();
	private final ProcessDumps dumps;
	private final ProcessStartup startup;
	private final ProcessShutdown shutdown;

	/**
	 * Creates a not-yet-started process generation.
	 *
	 * @param identity what the generation is and how it runs
	 */
	protected ManagedProcess(@NotNull ManagedProcessIdentity identity) {
		this.identity = identity;
		this.console = new ManagedProcessConsole(identity.name(), identity.consoleDirectory());
		this.dumps = new ProcessDumps(identity, console);
		this.startup = new ProcessStartup(identity, console, generation, dumps);
		this.shutdown = new ProcessShutdown(identity, console, generation, dumps);
	}

	@Override
	public @NotNull UUID executionId() {
		return executionId;
	}

	@Override
	public @NotNull <C extends ProcessCapability> C capability(@NotNull Class<C> type) {
		CapabilityOwner<ProcessCapability> capabilities = identity.capabilities();
		return capabilities == null ? RunningProcess.super.capability(type) : capabilities.capability(type);
	}

	@Override
	public boolean hasCapability(@NotNull Class<? extends ProcessCapability> type) {
		CapabilityOwner<ProcessCapability> capabilities = identity.capabilities();
		return capabilities != null && capabilities.hasCapability(type);
	}

	/**
	 * Launches the process and waits until it is ready: until it prints its readiness line, or, without one, until
	 * each of its listeners accepts connections. The scenario owner remains responsible for stopping a failed startup
	 * attempt.
	 *
	 * @param launch  creates the generation's execution
	 * @param timeout maximum wait for readiness
	 */
	public synchronized void start(@NotNull Supplier<ProcessExecution> launch, @NotNull Duration timeout) {
		startup.start(launch, timeout);
	}

	/**
	 * Abandons a start in progress from another thread: the readiness wait returns at once and the start
	 * fails, leaving its launched JVM for the owner's normal stop. Has no effect on a ready generation.
	 */
	public void cancelStart() {
		startup.cancel();
	}

	/**
	 * Requests graceful shutdown, then escalates to process-tree termination as needed.
	 * A broken command channel does not prevent termination and is reported after the process stops.
	 *
	 * @param timeout maximum wait for the workload to exit and for its last output
	 */
	public synchronized void stop(@NotNull Duration timeout) {
		shutdown.stop(timeout);
	}

	/**
	 * Kills the workload at once through its execution provider, without the stop command or the platform's
	 * shutdown sequence. A deliberate kill ends the generation {@link ProcessState#STOPPED} without failing it, and
	 * the console records it; a generation that already exited is handled as by {@link #stop(Duration)}.
	 *
	 * @param timeout maximum wait for the workload to exit and for its last output
	 * @throws ProcessException when the workload does not exit after it is killed
	 */
	public synchronized void kill(@NotNull Duration timeout) {
		shutdown.kill(timeout);
	}

	/**
	 * Returns the execution of this generation, or null before it launched.
	 *
	 * @return the generation's execution
	 */
	protected @Nullable ProcessExecution currentExecution() {
		return generation.execution();
	}

	/**
	 * Reports failure history even after cleanup changes the visible generation state to stopped.
	 *
	 * @return whether this generation failed before or during shutdown
	 */
	public boolean failed() {
		return generation.failed();
	}

	/**
	 * Suspends the running workload while it keeps its connections; the console records it.
	 *
	 * @throws IllegalStateException         when the process is not running
	 * @throws UnsupportedOperationException when its execution provider cannot suspend it
	 */
	public synchronized void freeze() {
		ProcessExecution current = generation.execution();
		if (current == null || !current.alive() || generation.state() != ProcessState.READY)
			throw new IllegalStateException("Process '" + identity.name() + "' is not running, so it cannot be frozen");
		if (generation.frozen()) return;

		current.freeze();
		generation.frozen(true);
		console.record("[Anvil] Process '" + identity.name() + "' was frozen on request");
	}

	/**
	 * Resumes a frozen workload; the console records it.
	 */
	public synchronized void thaw() {
		if (!generation.frozen()) return;

		ProcessExecution current = generation.execution();
		if (current != null) current.thaw();
		generation.frozen(false);
		console.record("[Anvil] Process '" + identity.name() + "' was thawed on request");
	}

	/**
	 * Requires a running JVM that answers: a frozen one would only once it is thawed.
	 *
	 * @throws IllegalStateException         when the process is not running or is frozen
	 * @throws UnsupportedOperationException when the process is no JVM
	 */
	public void requireDumpable() {
		String name = identity.name();
		if (!identity.jvm())
			throw new UnsupportedOperationException("Process '" + name + "' is no server or proxy, so it has no JVM to dump");
		if (generation.frozen()) throw new IllegalStateException("Process '" + name + "' is frozen; thaw it to dump it");
		if (generation.state() != ProcessState.READY) throw new IllegalStateException("Process '" + name + "' is not running");
	}

	/**
	 * Dumps what the JVM of the running workload holds to a file in the workspace; the console records it.
	 *
	 * @param kind what to dump
	 * @return the path of the written file below the workspace
	 * @throws ProcessException when the JVM does not make the dump
	 */
	public synchronized @NotNull String dump(@NotNull DumpKind kind) {
		requireDumpable();
		return dumps.take(Objects.requireNonNull(generation.execution()), kind);
	}

	@Override
	public boolean frozen() {
		return generation.frozen();
	}

	@Override
	public @NotNull InetSocketAddress listener(@NotNull String name) {
		InetSocketAddress listener = identity.listeners().get(name);
		if (listener == null) throw new IllegalArgumentException("Process '" + identity.name() + "' declares no listener '" + name + "'");

		return listener;
	}

	/**
	 * The directory on this machine that the process's console log is written to.
	 *
	 * @return console log directory
	 */
	public @NotNull Path consoleDirectory() {
		return identity.consoleDirectory();
	}

	@Override
	public @NotNull String name() {
		return identity.name();
	}

	@Override
	public @NotNull InetSocketAddress address() {
		return identity.address();
	}

	@Override
	public @NotNull ProcessFiles files() {
		return identity.files();
	}

	@Override
	public @NotNull ProcessState state() {
		return generation.state();
	}

	@Override
	public @NotNull ProcessConsole console() {
		return console;
	}
}
