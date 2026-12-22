package me.whereareiam.anvil.workbench.protocol.execution.model;

import lombok.Value;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import org.jetbrains.annotations.NotNull;

/**
 * Prepares a process in an execution session.
 */
@Value
public class PrepareTarget implements ExecutionRequest<PreparedTarget> {
	/**
	 * Handle of the session.
	 */
	@NotNull String session;

	/**
	 * What to prepare.
	 */
	@NotNull ProcessRequest request;

	@Override
	public @NotNull Class<PreparedTarget> responseType() {
		return PreparedTarget.class;
	}
}
