package me.whereareiam.anvil.workbench.protocol.launch.model;

import lombok.Value;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.workbench.protocol.model.Handle;
import org.jetbrains.annotations.NotNull;

/**
 * Starts a JVM beside the processes of an execution session.
 */
@Value
public class Launch implements LaunchRequest<Handle> {
	/**
	 * Handle of the execution session the JVM joins and ends with.
	 */
	@NotNull String session;

	/**
	 * What to start.
	 */
	@NotNull JavaMainLaunch launch;

	@Override
	public @NotNull Class<Handle> responseType() {
		return Handle.class;
	}
}
