package me.whereareiam.anvil.workbench.protocol.execution.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Runs a diagnostic command of a process, which must be a JVM.
 */
@Value
public class DiagnoseProcess implements ExecutionRequest<CommandOutput> {
	/**
	 * Handle of the running process.
	 */
	@NotNull String handle;

	/**
	 * Longest wait in milliseconds.
	 */
	long timeoutMillis;

	/**
	 * Diagnostic command and its arguments.
	 */
	@NotNull List<String> command;

	/**
	 * Creates the request.
	 *
	 * @param handle        handle of the running process
	 * @param timeoutMillis longest wait in milliseconds
	 * @param command       command and its arguments; the request keeps a copy
	 */
	public DiagnoseProcess(@NotNull String handle, long timeoutMillis, @NotNull List<String> command) {
		this.handle = handle;
		this.timeoutMillis = timeoutMillis;
		this.command = List.copyOf(command);
	}

	@Override
	public @NotNull Class<CommandOutput> responseType() {
		return CommandOutput.class;
	}
}
