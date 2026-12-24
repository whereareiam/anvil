package me.whereareiam.anvil.environment.execution.managed.slot;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.scenario.extension.ScenarioObserver;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedLaunch;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.execution.managed.FirstFailure;
import me.whereareiam.anvil.environment.execution.managed.process.ManagedProcess;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import me.whereareiam.anvil.environment.execution.managed.process.type.ManagedContainer;
import me.whereareiam.anvil.environment.execution.managed.process.type.ManagedProxy;
import me.whereareiam.anvil.environment.execution.managed.process.type.ManagedServer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * Owns the generations of one process: each start, restart, stop, kill, freeze and thaw, with the launch
 * attachments of the current generation. Its {@link ProcessSlot} is the one door to it.
 */
@RequiredArgsConstructor
public final class ProcessGenerations {
	private final @NotNull ProcessSpec spec;
	private final @NotNull ProcessTarget target;
	private final @NotNull ProcessTimeouts timeouts;
	private final @Nullable ScenarioObserver observer;

	private @Nullable PreparedLaunch launch;
	private volatile @Nullable ManagedProcess current;
	private volatile boolean failed;
	private volatile boolean cancelled;

	/**
	 * Starts a new generation from the prepared inputs, unless the current one is ready.
	 *
	 * @param prepared supplies the process's prepared inputs, refusing a process that is not prepared
	 * @return the ready generation
	 */
	synchronized @NotNull ManagedProcess start(@NotNull Supplier<PreparedProcess> prepared) {
		PreparedProcess inputs = prepared.get();
		if (current != null && current.state() == ProcessState.READY) return current;

		if (cancelled) throw new IllegalStateException("Cannot start process '" + name() + "' while the scenario is finishing");

		return FirstFailure.undoing(this::stop, () -> {
			if (current != null && (launch != null || current.state() != ProcessState.STOPPED)) stop();
			PreparedLaunch preparedLaunch = inputs.launch();
			launch = preparedLaunch;
			ManagedProcess process = create(inputs);
			current = process;

			// A cancellation that read the previous generation is caught here; a later one sees this one.
			if (cancelled) process.cancelStart();
			if (observer != null) observer.processCreated(process);

			process.start(() -> target.start(preparedLaunch.command()), timeouts.startup());
			attach(preparedLaunch, process);

			return process;
		});
	}

	synchronized @NotNull ManagedProcess restart(@NotNull Supplier<PreparedProcess> prepared) {
		if (current == null) throw new IllegalStateException("Process has not started: " + name());

		stop();
		return start(prepared);
	}

	private ManagedProcess create(PreparedProcess prepared) {
		ManagedProcessIdentity identity = ManagedProcessIdentity.builder()
				.name(name())
				.address(target.address())
				.listeners(target.listeners())
				.consoleDirectory(spec.consoleDirectory())
				.files(prepared.files())
				.capabilities(spec.container() ? null : prepared.capabilities())
				.jvm(!spec.container())
				.readinessPattern(spec.readinessPattern())
				.stopCommand(spec.stopCommand())
				.build();
		if (spec.container()) return new ManagedContainer(identity);
		if (spec.proxy()) return new ManagedProxy(identity);

		return new ManagedServer(identity);
	}

	/**
	 * Attaches the ready generation, such as its platform agent connection. The process printed its readiness
	 * line, so a failure here names the process and keeps its output, which records why its agent is absent.
	 */
	private void attach(PreparedLaunch preparedLaunch, ManagedProcess process) {
		try {
			preparedLaunch.started();
		} catch (RuntimeException failure) {
			List<String> tail = process.console().tail(30);
			throw new ProcessException(name(), "Process '" + name() + "' became ready, but attaching to it failed: "
					+ failure.getMessage() + (tail.isEmpty() ? "" : "\nLast output:\n" + String.join("\n", tail)), failure);
		}
	}

	synchronized void stop() {
		end(this::stopProcess);
	}

	synchronized void kill() {
		end(this::killProcess);
	}

	void requireRunning() {
		ManagedProcess process = current;
		if (process == null || process.state() != ProcessState.READY)
			throw new IllegalStateException("Process '" + name() + "' is not running");
	}

	synchronized void freeze() {
		current().freeze();
	}

	void requireDumpable() {
		current().requireDumpable();
	}

	synchronized @NotNull String dump(DumpKind kind) {
		return current().dump(kind);
	}

	synchronized void thaw() {
		ManagedProcess process = current;
		if (process != null) process.thaw();
	}

	private void end(Runnable ending) {
		FirstFailure failure = new FirstFailure();
		failure.attempt(this::closeLaunch);
		failure.attempt(ending);
		failure.rethrow();
	}

	void cancelStart() {
		cancelled = true;
		ManagedProcess process = current;
		if (process != null) process.cancelStart();
	}

	@NotNull ManagedProcess current() {
		ManagedProcess process = current;
		if (process == null) throw new IllegalStateException("Process has not started: " + name());

		return process;
	}

	@Nullable ManagedProcess currentOrNull() {
		return current;
	}

	void closeLaunch() {
		PreparedLaunch owned = launch;
		launch = null;
		if (owned != null) owned.close();
	}

	void stopProcess() {
		ManagedProcess process = current;
		if (process == null) return;

		try {
			process.stop(timeouts.shutdown());
		} finally {
			failed |= process.failed();
		}
	}

	private void killProcess() {
		ManagedProcess process = current;
		if (process == null) return;

		try {
			process.kill(timeouts.shutdown());
		} finally {
			failed |= process.failed();
		}
	}

	boolean failed() {
		ManagedProcess process = current;
		return failed || process != null && process.failed();
	}

	private String name() {
		return spec.request().name();
	}
}
