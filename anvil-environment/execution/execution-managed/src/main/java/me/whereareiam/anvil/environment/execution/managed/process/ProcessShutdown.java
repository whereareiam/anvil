package me.whereareiam.anvil.environment.execution.managed.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.managed.FirstFailure;
import me.whereareiam.anvil.environment.execution.managed.process.console.ManagedProcessConsole;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;

/**
 * Ends one process generation: gracefully through its stop command, escalating to termination of its process tree,
 * or at once by killing it, and settles a generation whose workload already exited.
 */
@RequiredArgsConstructor
final class ProcessShutdown {
	private final @NotNull ManagedProcessIdentity identity;
	private final @NotNull ManagedProcessConsole console;
	private final @NotNull GenerationState generation;
	private final @NotNull ProcessDumps dumps;

	/**
	 * Requests graceful shutdown, then escalates to process-tree termination as needed.
	 * A broken command channel does not prevent termination and is reported after the process stops. A workload
	 * that took its stop command but did not exit within the timeout is terminated and fails the generation: its
	 * shutdown hung, which a clean stop would have hidden.
	 *
	 * @param timeout maximum wait for the workload to exit and for its last output
	 * @throws ProcessException when the stop command could not be sent, or the workload had to be terminated after it
	 */
	void stop(@NotNull Duration timeout) {
		generation.thawForEnding();
		ProcessExecution current = generation.execution();
		if (current == null || !current.alive()) {
			settleEnded(current, timeout);
			return;
		}

		ProcessState previous = generation.beginStop();
		boolean graceful = previous == ProcessState.READY && identity.stopCommand() != null;
		ProcessException commandFailure = graceful ? requestStop() : null;
		boolean awaited = graceful && commandFailure == null;

		FirstFailure dump = new FirstFailure();
		Ending ending;
		try {
			ending = stopAndAwait(current, timeout, !awaited, dump);
			if (awaited && ending != Ending.EXITED) generation.stoppedByForce();
			else generation.stopped();
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			current.terminate(true);
			generation.markFailed();
			throw shutdownFailure("Interrupted while stopping process '" + identity.name() + "'", failure, commandFailure);
		} catch (ProcessException failure) {
			generation.markFailed();
			if (commandFailure != null) failure.addSuppressed(commandFailure);
			throw failure;
		} finally {
			console.closeInput();
		}

		console.awaitOutput(timeout);
		if (commandFailure != null) throw commandFailure;
		if (awaited && ending != Ending.EXITED) {
			String name = identity.name();
			throw dump.suppressedOn(new ProcessException(name, "Process '" + name + "' did not stop within " + timeout
					+ " of its stop command and was " + ending.description));
		}
	}

	/**
	 * Kills the workload at once through its execution provider, without the stop command or the platform's
	 * shutdown sequence; a generation that already exited is handled as by {@link #stop(Duration)}.
	 *
	 * @param timeout maximum wait for the workload to exit and for its last output
	 */
	void kill(@NotNull Duration timeout) {
		generation.thawForEnding();
		ProcessExecution current = generation.execution();
		if (current == null || !current.alive()) {
			stop(timeout);
			return;
		}

		String name = identity.name();
		generation.beginStop();
		try {
			current.terminate(true);
			if (!current.await(timeout))
				throw new ProcessException(name, "Process '" + name + "' did not exit within " + timeout + " after it was killed");
			generation.stopped();
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			generation.markFailed();
			throw new ProcessException(name, "Interrupted while killing process '" + name + "'", failure);
		} catch (ProcessException failure) {
			generation.markFailed();
			throw failure;
		} finally {
			console.closeInput();
		}
		console.awaitOutput(timeout);
		console.record("[Anvil] Process '" + name + "' was killed on request without a clean shutdown");
	}

	/**
	 * Settles a generation that never launched or whose workload already exited: an exit nobody asked for fails it,
	 * and its console closes once the last output arrived.
	 */
	private void settleEnded(@Nullable ProcessExecution current, Duration timeout) {
		generation.settle();
		console.closeInput();
		if (current == null) {
			console.closeOutput();
			return;
		}

		// The process is gone, but its last output may still be on its way into the workspace.
		console.awaitOutput(timeout);
	}

	private @Nullable ProcessException requestStop() {
		try {
			console.sendCommand(identity.stopCommand());
			return null;
		} catch (ProcessException failure) {
			return failure;
		}
	}

	/**
	 * Waits for the workload to exit and ends it when it does not. The threads of one that hangs are dumped first,
	 * whose failure is kept aside, because the workload must end all the same.
	 */
	private Ending stopAndAwait(ProcessExecution current, Duration timeout, boolean terminateImmediately, FirstFailure dump)
			throws InterruptedException {
		if (!terminateImmediately) {
			if (current.await(timeout)) return Ending.EXITED;
			dump.attempt(() -> dumps.ofHanging(current, "did not stop in time"));
		}

		long escalationMillis = Math.max(1000, timeout.toMillis() / 3);
		current.terminate(false);
		if (current.await(Duration.ofMillis(escalationMillis))) return Ending.TERMINATED;

		current.terminate(true);
		if (current.await(Duration.ofMillis(escalationMillis))) return Ending.KILLED;

		String name = identity.name();
		throw new ProcessException(name, "Process '" + name + "' did not exit after forced termination");
	}

	/**
	 * How a stopped workload ended: by itself, or terminated by Anvil.
	 */
	@RequiredArgsConstructor
	private enum Ending {
		EXITED("stopped"),
		TERMINATED("terminated"),
		KILLED("killed");

		private final String description;
	}

	private ProcessException shutdownFailure(String message, Throwable cause, @Nullable ProcessException commandFailure) {
		ProcessException failure = new ProcessException(identity.name(), message, cause);
		if (commandFailure != null) failure.addSuppressed(commandFailure);

		return failure;
	}
}
