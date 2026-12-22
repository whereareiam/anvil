package me.whereareiam.anvil.api.player.model;

import lombok.Builder;
import lombok.Value;

/**
 * Immutable immediate snapshot of one simulated player's core lifecycle state.
 *
	 * <p>Capability-specific state is exposed by each capability instead of coupling this core model to
	 * every installed capability.</p>
 */
@Value
@Builder(toBuilder = true)
public class PlayerState {
	boolean destroyed;
}
