package me.whereareiam.anvil.workbench.remote.execution;

import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.protocol.connection.model.Stdio;
import me.whereareiam.anvil.workbench.protocol.execution.model.AwaitProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CheckProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.CommandOutput;
import me.whereareiam.anvil.workbench.protocol.execution.model.DiagnoseProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.ExecuteInProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.FreezeProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.TerminateProcess;
import me.whereareiam.anvil.workbench.protocol.execution.model.ThawProcess;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLSocket;

/**
 * A process running on a workbench on another machine. Its output and input travel over a stream connection of
 * their own; whether and when it ends the engine asks the workbench.
 */
final class RemoteProcessExecution implements ProcessExecution {
	private static final Duration EXIT_POLL = Duration.ofMinutes(5);

	private final @NotNull WorkbenchConnection connection;
	private final @NotNull String handle;
	private final @NotNull SSLSocket stdio;
	private final @NotNull CompletableFuture<Void> exit = new CompletableFuture<>();

	private RemoteProcessExecution(@NotNull WorkbenchConnection connection, @NotNull String handle, @NotNull SSLSocket stdio) {
		this.connection = connection;
		this.handle = handle;
		this.stdio = stdio;
		Thread.ofVirtual().name("anvil-remote-exit").start(this::watchExit);
	}

	/**
	 * Attaches to a process the workbench started.
	 *
	 * @param connection connection to the workbench
	 * @param handle the process's handle
	 * @return the attached execution
	 */
	static @NotNull RemoteProcessExecution attach(@NotNull WorkbenchConnection connection, @NotNull String handle) {
		try {
			return new RemoteProcessExecution(connection, handle, connection.stream((token, session) -> new Stdio(token, session, handle)));
		} catch (IOException failure) {
			connection.call(new TerminateProcess(handle, true));
			throw new WorkbenchException("Could not attach to a process on workbench '" + connection.pairing().name() + "'", failure);
		}
	}

	private void watchExit() {
		try {
			while (!await(EXIT_POLL)) {
				// A long wait per request keeps the workbench's answer from timing out anywhere on the way.
			}
			exit.complete(null);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException lost) {
			exit.completeExceptionally(lost);
		}
	}

	@Override
	public @NotNull InputStream output() {
		try {
			return stdio.getInputStream();
		} catch (IOException failure) {
			throw new WorkbenchException("The output of a process on the workbench is unavailable", failure);
		}
	}

	@Override
	public @NotNull OutputStream input() {
		try {
			return stdio.getOutputStream();
		} catch (IOException failure) {
			throw new WorkbenchException("The input of a process on the workbench is unavailable", failure);
		}
	}

	@Override
	public boolean alive() {
		return !exit.isDone() && connection.call(new CheckProcess(handle)).alive();
	}

	@Override
	public @NotNull CompletableFuture<Void> onExit() {
		return exit;
	}

	@Override
	public boolean await(@NotNull Duration timeout) throws InterruptedException {
		if (exit.isDone()) return true;
		if (Thread.interrupted()) throw new InterruptedException();

		return connection.call(new AwaitProcess(handle, timeout.toMillis())).ended();
	}

	@Override
	public void terminate(boolean force) {
		connection.call(new TerminateProcess(handle, force));
	}

	@Override
	public void freeze() {
		connection.call(new FreezeProcess(handle));
	}

	@Override
	public void thaw() {
		connection.call(new ThawProcess(handle));
	}

	@Override
	public @NotNull RunningContainer.CommandResult execute(@NotNull Duration timeout, @NotNull String... command) {
		return result(connection.call(new ExecuteInProcess(handle, timeout.toMillis(), List.of(command))));
	}

	@Override
	public @NotNull RunningContainer.CommandResult diagnose(@NotNull Duration timeout, @NotNull String... command) {
		return result(connection.call(new DiagnoseProcess(handle, timeout.toMillis(), List.of(command))));
	}

	private static RunningContainer.CommandResult result(CommandOutput output) {
		return new RunningContainer.CommandResult(output.exitCode(), output.output());
	}
}
