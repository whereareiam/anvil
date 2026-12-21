package me.whereareiam.anvil.environment.execution.managed.process.type;

import me.whereareiam.anvil.api.process.type.RunningServer;
import me.whereareiam.anvil.environment.execution.managed.process.ManagedProcess;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;

/**
 * Process-backed runtime view of a Minecraft server.
 */
public final class ManagedServer extends ManagedProcess implements RunningServer {
	/**
	 * Creates a not-yet-started managed server.
	 *
	 * @param identity what the server is and how it runs
	 */
	public ManagedServer(@NotNull ManagedProcessIdentity identity) {
		super(identity);
	}
}
