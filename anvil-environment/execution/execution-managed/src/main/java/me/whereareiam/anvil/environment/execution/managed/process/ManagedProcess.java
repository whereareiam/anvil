package me.whereareiam.anvil.environment.execution.managed.process;

import lombok.Getter;
import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.ProcessConsole;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.type.ProcessState;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.managed.FirstFailure;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Supervises the lifecycle of one Minecraft server or proxy process generation.
 * Command I/O and output capture are owned by its console.
 */
public abstract class ManagedProcess implements RunningProcess {
	private final String name;
	private final UUID executionId = UUID.randomUUID();
	private final @Nullable CapabilityOwner<ProcessCapability> capabilities;
	private final InetSocketAddress address;
	private final Map<String, InetSocketAddress> listeners;
	/**
	 * The directory on this machine that the process's console log is written to.
	 *
	 * @return console log directory
	 */
	@Getter
	private final @NotNull Path workDirectory;
	private final ProcessFiles files;
	private final ManagedProcessConsole console;
	private final AtomicReference<ProcessState> state = new AtomicReference<>(ProcessState.CREATED);
	private final CountDownLatch readiness = new CountDownLatch(1);

	private @Nullable ProcessExecution process;
	private volatile boolean failed;
	private volatile boolean cancelled;
	private volatile boolean frozen;
	private @Nullable String stopCommand = "stop";

	/**
	 * Creates a not-yet-started process generation.
	 */
	protected ManagedProcess(
			@NotNull String name,
			@NotNull InetSocketAddress address,
			@NotNull Map<String, InetSocketAddress> listeners,
			@NotNull Path workDirectory,
			@NotNull ProcessFiles files,
			@Nullable CapabilityOwner<ProcessCapability> capabilities
	) {
		this.name = name;
		this.capabilities = capabilities;
		this.address = address;
		this.listeners = Map.copyOf(listeners);

		this.workDirectory = workDirectory;
		this.files = files;
		this.console = new ManagedProcessConsole(name, workDirectory);
	}

	@Override
	public @NotNull UUID executionId() {
		return executionId;
	}

	@Override
	public @NotNull <C extends ProcessCapability> C capability(@NotNull Class<C> type) {
		return capabilities == null ? RunningProcess.super.capability(type) : capabilities.capability(type);
	}

	@Override
	public boolean hasCapability(@NotNull Class<? extends ProcessCapability> type) {
		return capabilities != null && capabilities.hasCapability(type);
	}

	/**
	 * Launches the process and waits until it is ready: until it prints its readiness line, or, without one, until
	 * each of its listeners reaches a listener. The scenario owner remains responsible for stopping a failed startup
	 * attempt.
	 *
	 * @param stopCommand the console command that stops the process, or null to have its execution stop it
	 */
	public synchronized void start(
			@NotNull Supplier<ProcessExecution> launch,
			@Nullable Pattern readinessPattern,
			@Nullable String stopCommand,
			@NotNull Duration timeout
	) {
		if (!state.compareAndSet(ProcessState.CREATED, ProcessState.STARTING))
			throw new IllegalStateException("Process '" + name + "' cannot start from state " + state.get());

		this.stopCommand = stopCommand;
		try {
			FirstFailure.undoing(this::markFailed, () -> {
				if (cancelled) throw cancellation();

				ProcessExecution launched = launch.get();
				process = launched;
				console.attach(launched, readinessPattern, this::becameReady, this::outputEnded);
				launched.onExit().thenRun(this::exited);
				if (readinessPattern == null) probeListeners();
				awaitReadiness(launched, timeout);
			});
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProcessException(name, "Interrupted while starting process '" + name + "'", failure);
		}
	}

	/**
	 * Abandons a start in progress from another thread: the readiness wait returns at once and the start
	 * fails, leaving its launched JVM for the owner's normal stop. Has no effect on a ready generation.
	 */
	public void cancelStart() {
		cancelled = true;
		readiness.countDown();
	}

	/**
	 * Requests graceful shutdown, then escalates to process-tree termination as needed.
	 * A broken command channel does not prevent termination and is reported after the process stops.
	 */
	public synchronized void stop(@NotNull Duration timeout) {
		thawForEnding();
		ProcessExecution current = process;
		if (current == null || !current.alive()) {
			settleEnded(current, timeout);
			return;
		}

		ProcessState previous = state.getAndSet(ProcessState.STOPPING);
		if (previous == ProcessState.FAILED) failed = true;
		boolean graceful = previous == ProcessState.READY && stopCommand != null;
		ProcessException commandFailure = graceful ? requestStop() : null;
		try {
			stopAndAwait(current, timeout, !graceful || commandFailure != null);
			state.set(ProcessState.STOPPED);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			terminateTree(current, true);
			markFailed();
			throw shutdownFailure("Interrupted while stopping process '" + name + "'", failure, commandFailure);
		} catch (ProcessException failure) {
			markFailed();
			if (commandFailure != null) failure.addSuppressed(commandFailure);
			throw failure;
		} finally {
			console.closeInput();
		}
		console.awaitOutput(timeout);

		if (commandFailure != null) throw commandFailure;
	}

	/**
	 * Settles a generation that never launched or whose workload already exited: an exit nobody asked for fails it,
	 * and its console closes once the last output arrived.
	 */
	private void settleEnded(@Nullable ProcessExecution current, Duration timeout) {
		ProcessState previous = state.getAndSet(ProcessState.STOPPED);
		if (current != null && previous != ProcessState.STOPPING && previous != ProcessState.STOPPED) failed = true;
		console.closeInput();
		if (current == null) {
			console.closeOutput();
			return;
		}

		// The process is gone, but its last output may still be on its way into the workspace.
		console.awaitOutput(timeout);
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
		thawForEnding();
		ProcessExecution current = process;
		if (current == null || !current.alive()) {
			stop(timeout);
			return;
		}

		ProcessState previous = state.getAndSet(ProcessState.STOPPING);
		if (previous == ProcessState.FAILED) failed = true;
		try {
			terminateTree(current, true);
			if (!current.await(timeout))
				throw new ProcessException(name, "Process '" + name + "' did not exit within " + timeout + " after it was killed");
			state.set(ProcessState.STOPPED);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			markFailed();
			throw new ProcessException(name, "Interrupted while killing process '" + name + "'", failure);
		} catch (ProcessException failure) {
			markFailed();
			throw failure;
		} finally {
			console.closeInput();
		}
		console.awaitOutput(timeout);
		console.record("[Anvil] Process '" + name + "' was killed on request without a clean shutdown");
	}

	private void awaitReadiness(ProcessExecution launched, Duration timeout) throws InterruptedException {
		if (!readiness.await(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
			markFailed();
			throw new ProcessException(name, "Process '" + name + "' did not become ready within " + timeout
					+ console.diagnosticTail());
		}
		if (launched.alive() && state.get() == ProcessState.READY) return;
		if (cancelled) throw cancellation();

		markFailed();
		throw new ProcessException(name, "Process '" + name + "' exited or ended output before becoming ready"
				+ console.diagnosticTail());
	}

	private ProcessException cancellation() {
		markFailed();

		return new ProcessException(name, "Start of process '" + name + "' was cancelled because the scenario is finishing");
	}

	private void probeListeners() {
		ListenerProbe probe = new ListenerProbe(listeners.values());
		Thread.ofVirtual().name("anvil-readiness-" + name).start(() -> {
			try {
				if (probe.await(() -> state.get() == ProcessState.STARTING && !cancelled)) becameReady();
			} catch (InterruptedException ignored) {
				Thread.currentThread().interrupt();
			}
		});
	}

	/**
	 * Returns the execution of this generation, or null before it launched.
	 */
	protected @Nullable ProcessExecution currentExecution() {
		return process;
	}

	private void becameReady() {
		if (state.compareAndSet(ProcessState.STARTING, ProcessState.READY)) readiness.countDown();
	}

	private void outputEnded() {
		if (state.compareAndSet(ProcessState.STARTING, ProcessState.FAILED)) { failed = true; readiness.countDown(); }
	}

	private void exited() {
		ProcessState stopped = state.updateAndGet(current -> current == ProcessState.STOPPING || current == ProcessState.STOPPED
				? current : ProcessState.FAILED);
		if (stopped == ProcessState.FAILED) failed = true;
		readiness.countDown();
		console.closeInput();
	}

	/**
	 * Reports failure history even after cleanup changes the visible generation state to stopped.
	 *
	 * @return whether this generation failed before or during shutdown
	 */
	public boolean failed() {
		return failed || state.get() == ProcessState.FAILED;
	}

	private void markFailed() {
		failed = true;
		state.set(ProcessState.FAILED);
	}

	private @Nullable ProcessException requestStop() {
		try {
			console.sendCommand(stopCommand);
			return null;
		} catch (ProcessException failure) {
			return failure;
		}
	}

	private void stopAndAwait(ProcessExecution current, Duration timeout, boolean terminateImmediately) throws InterruptedException {
		if (!terminateImmediately && current.await(timeout)) return;

		long escalationMillis = Math.max(1000, timeout.toMillis() / 3);
		terminateTree(current, false);
		if (current.await(Duration.ofMillis(escalationMillis))) return;

		terminateTree(current, true);
		if (current.await(Duration.ofMillis(escalationMillis))) return;

		throw new ProcessException(name, "Process '" + name + "' did not exit after forced termination");
	}

	private void terminateTree(ProcessExecution current, boolean force) {
		current.terminate(force);
	}

	private ProcessException shutdownFailure(String message, Throwable cause, @Nullable ProcessException commandFailure) {
		ProcessException failure = new ProcessException(name, message, cause);
		if (commandFailure != null) failure.addSuppressed(commandFailure);

		return failure;
	}

	/**
	 * Suspends the running workload while it keeps its connections; the console records it.
	 *
	 * @throws IllegalStateException         when the process is not running
	 * @throws UnsupportedOperationException when its execution provider cannot suspend it
	 */
	public synchronized void freeze() {
		ProcessExecution current = process;
		if (current == null || !current.alive() || state.get() != ProcessState.READY)
			throw new IllegalStateException("Process '" + name + "' is not running, so it cannot be frozen");
		if (frozen) return;

		current.freeze();
		frozen = true;
		console.record("[Anvil] Process '" + name + "' was frozen on request");
	}

	/**
	 * Resumes a frozen workload; the console records it.
	 */
	public synchronized void thaw() {
		if (!frozen) return;

		ProcessExecution current = process;
		if (current != null) current.thaw();
		frozen = false;
		console.record("[Anvil] Process '" + name + "' was thawed on request");
	}

	@Override
	public boolean frozen() {
		return frozen;
	}

	// A frozen workload takes no stop command and Docker refuses to stop a paused container.
	private void thawForEnding() {
		if (!frozen) return;

		ProcessExecution current = process;
		if (current != null) current.thaw();
		frozen = false;
	}

	@Override
	public @NotNull InetSocketAddress listener(@NotNull String name) {
		InetSocketAddress listener = listeners.get(name);
		if (listener == null) throw new IllegalArgumentException("Process '" + this.name + "' declares no listener '" + name + "'");

		return listener;
	}

	@Override
	public @NotNull String name() {
		return name;
	}

	@Override
	public @NotNull InetSocketAddress address() {
		return address;
	}

	@Override
	public @NotNull ProcessFiles files() {
		return files;
	}

	@Override
	public @NotNull ProcessState state() {
		return state.get();
	}

	@Override
	public @NotNull ProcessConsole console() {
		return console;
	}
}
