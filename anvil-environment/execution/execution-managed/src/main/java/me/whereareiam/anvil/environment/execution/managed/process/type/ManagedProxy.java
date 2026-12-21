package me.whereareiam.anvil.environment.execution.managed.process.type;

import me.whereareiam.anvil.api.process.type.RunningProxy;
import me.whereareiam.anvil.environment.execution.managed.process.ManagedProcess;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;

/**
 * Process-backed runtime view of a Minecraft proxy.
 */
public final class ManagedProxy extends ManagedProcess implements RunningProxy {
	/**
	 * Creates a not-yet-started managed proxy.
	 *
	 * @param identity what the proxy is and how it runs
	 */
	public ManagedProxy(@NotNull ManagedProcessIdentity identity) {
		super(identity);
	}
}
