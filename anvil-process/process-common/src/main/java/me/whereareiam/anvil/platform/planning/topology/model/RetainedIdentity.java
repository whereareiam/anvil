package me.whereareiam.anvil.platform.planning.topology.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.network.model.NetworkPolicy;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What makes two declarations of processes that outlive their scenario the same running processes: the scenario's
 * execution provider, network policy and timeouts, and each process as it would run. Equal identities may share one
 * running group; the engine keeps its groups by this identity.
 */
@Value
@Builder
public class RetainedIdentity {
	/**
	 * The execution provider the processes run on, or null for the engine's default.
	 */
	@Nullable String executionProviderId;

	/**
	 * The network policy the processes run under.
	 */
	@NotNull NetworkPolicy networkPolicy;

	/**
	 * The timeouts the processes start and stop within.
	 */
	@NotNull ProcessTimeouts processTimeouts;

	/**
	 * Each process as it would run, in the plan's order.
	 */
	@NotNull @Singular("process") List<RetainedProcessIdentity> processes;
}
