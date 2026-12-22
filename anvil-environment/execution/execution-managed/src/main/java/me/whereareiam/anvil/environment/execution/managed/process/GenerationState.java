package me.whereareiam.anvil.environment.execution.managed.process;

import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicReference;

/**
 * The state one process generation's startup, shutdown and freezing share: where it is in its lifecycle, its
 * execution once launched, whether it ever failed and whether it is frozen.
 */
final class GenerationState {
	private final AtomicReference<ProcessState> state = new AtomicReference<>(ProcessState.CREATED);
	/**
	 * The generation's execution, or null before it launched.
	 */
	@Getter
	private volatile @Nullable ProcessExecution execution;
	private volatile boolean failed;
	@Getter
	@Setter
	private volatile boolean frozen;

	@NotNull ProcessState state() {
		return state.get();
	}

	/**
	 * Begins the generation's start, which only a generation that never started may do.
	 *
	 * @return whether the generation was created and is now starting
	 */
	boolean beginStart() {
		return state.compareAndSet(ProcessState.CREATED, ProcessState.STARTING);
	}

	void launched(@NotNull ProcessExecution execution) {
		this.execution = execution;
	}

	/**
	 * Makes a starting generation ready.
	 *
	 * @return whether the generation was starting and is now ready
	 */
	boolean becomeReady() {
		return state.compareAndSet(ProcessState.STARTING, ProcessState.READY);
	}

	/**
	 * Fails a starting generation whose output ended before it was ready.
	 *
	 * @return whether the generation was starting and has now failed
	 */
	boolean endOutput() {
		if (!state.compareAndSet(ProcessState.STARTING, ProcessState.FAILED)) return false;

		failed = true;
		return true;
	}

	/**
	 * Records that the workload exited, which fails the generation unless it was being stopped.
	 */
	void exit() {
		ProcessState stopped = state.updateAndGet(current -> current == ProcessState.STOPPING || current == ProcessState.STOPPED
				? current : ProcessState.FAILED);
		if (stopped == ProcessState.FAILED) failed = true;
	}

	/**
	 * Begins stopping a running generation, keeping an earlier failure.
	 *
	 * @return the state the generation was in
	 */
	@NotNull ProcessState beginStop() {
		ProcessState previous = state.getAndSet(ProcessState.STOPPING);
		if (previous == ProcessState.FAILED) failed = true;

		return previous;
	}

	/**
	 * Settles a generation that never launched or whose workload already exited: an exit nobody asked for fails it.
	 */
	void settle() {
		ProcessState previous = state.getAndSet(ProcessState.STOPPED);
		if (execution != null && previous != ProcessState.STOPPING && previous != ProcessState.STOPPED) failed = true;
	}

	void stopped() {
		state.set(ProcessState.STOPPED);
	}

	/**
	 * Stops a generation whose workload had to be terminated after its stop command, which fails it.
	 */
	void stoppedByForce() {
		failed = true;
		state.set(ProcessState.STOPPED);
	}

	void markFailed() {
		failed = true;
		state.set(ProcessState.FAILED);
	}

	/**
	 * Reports failure history even after cleanup changes the visible state to stopped.
	 *
	 * @return whether the generation failed before or during shutdown
	 */
	boolean failed() {
		return failed || state.get() == ProcessState.FAILED;
	}

	/**
	 * Resumes a frozen workload before it ends, without recording it: a frozen workload takes no stop command and
	 * Docker refuses to stop a paused container.
	 */
	void thawForEnding() {
		if (!frozen) return;

		ProcessExecution current = execution;
		if (current != null) current.thaw();
		frozen = false;
	}
}
