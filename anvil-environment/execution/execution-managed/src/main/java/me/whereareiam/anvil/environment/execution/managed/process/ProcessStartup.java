package me.whereareiam.anvil.environment.execution.managed.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.managed.FirstFailure;
import me.whereareiam.anvil.environment.execution.managed.process.console.ManagedProcessConsole;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Starts one process generation and waits until it is ready: until it prints its readiness line, or, without one,
 * until each of its listeners accepts connections. Another thread may cancel the wait.
 */
@RequiredArgsConstructor
final class ProcessStartup {
	private final @NotNull ManagedProcessIdentity identity;
	private final @NotNull ManagedProcessConsole console;
	private final @NotNull GenerationState generation;
	private final @NotNull ProcessDumps dumps;
	private final CountDownLatch readiness = new CountDownLatch(1);
	private volatile boolean cancelled;

	/**
	 * Launches the generation and waits until it is ready. The scenario owner remains responsible for stopping a
	 * failed startup attempt.
	 *
	 * @param launch  creates the generation's execution
	 * @param timeout maximum wait for readiness
	 */
	void start(@NotNull Supplier<ProcessExecution> launch, @NotNull Duration timeout) {
		String name = identity.name();
		if (!generation.beginStart())
			throw new IllegalStateException("Process '" + name + "' cannot start from state " + generation.state());

		try {
			FirstFailure.undoing(generation::markFailed, () -> {
				if (cancelled) throw cancellation();

				ProcessExecution launched = launch.get();
				generation.launched(launched);
				console.attach(launched, identity.readinessPattern(), this::becameReady, this::outputEnded);
				launched.onExit().thenRun(this::exited);
				if (identity.readinessPattern() == null) probeListeners();
				awaitReadiness(launched, timeout);
			});
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProcessException(name, "Interrupted while starting process '" + name + "'", failure);
		}
	}

	/**
	 * Abandons a start in progress from another thread: the readiness wait returns at once and the start fails,
	 * leaving its launched JVM for the owner's normal stop. Has no effect on a ready generation.
	 */
	void cancel() {
		cancelled = true;
		readiness.countDown();
	}

	private void awaitReadiness(ProcessExecution launched, Duration timeout) throws InterruptedException {
		String name = identity.name();
		if (!readiness.await(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
			generation.markFailed();
			// Made first, so it shows what the process printed last and not the end of its threads.
			ProcessException late = new ProcessException(name, "Process '" + name + "' did not become ready within " + timeout
					+ console.diagnosticTail());
			FirstFailure dump = new FirstFailure();
			dump.attempt(() -> dumps.ofHanging(launched, "did not become ready in time"));
			throw dump.suppressedOn(late);
		}
		if (launched.alive() && generation.state() == ProcessState.READY) return;
		if (cancelled) throw cancellation();

		generation.markFailed();
		throw new ProcessException(name, "Process '" + name + "' exited or ended output before becoming ready"
				+ console.diagnosticTail());
	}

	private ProcessException cancellation() {
		generation.markFailed();

		String name = identity.name();
		return new ProcessException(name, "Start of process '" + name + "' was cancelled because the scenario is finishing");
	}

	private void probeListeners() {
		ListenerProbe probe = new ListenerProbe(identity.listeners().values());
		Thread.ofVirtual().name("anvil-readiness-" + identity.name()).start(() -> {
			try {
				if (probe.await(() -> generation.state() == ProcessState.STARTING && !cancelled)) becameReady();
			} catch (InterruptedException ignored) {
				Thread.currentThread().interrupt();
			}
		});
	}

	private void becameReady() {
		if (generation.becomeReady()) readiness.countDown();
	}

	private void outputEnded() {
		if (generation.endOutput()) readiness.countDown();
	}

	private void exited() {
		generation.exit();
		readiness.countDown();
		console.closeInput();
	}
}
