package me.whereareiam.anvil.platform.planning.topology;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;

/**
 * Immutable forwarding assignments derived from the validated process topology.
 */
@RequiredArgsConstructor
public final class ForwardingPlan {
	/**
	 * The deterministic connected-component assignments.
	 */
	@Getter
	private final @NotNull List<Group> groups;

	/**
	 * One forwarding assignment shared by all processes in a connected component.
	 */
	@Value
	public static class Group {
		@NotNull Set<String> processes;
		@NotNull ForwardingMode mode;
		boolean proxyOnlineMode;
	}
}
