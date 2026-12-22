package me.whereareiam.anvil.tooling.builtin;

import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.tooling.api.observation.model.ObservationDefinition;
import me.whereareiam.anvil.tooling.api.observation.model.ObservationValue;
import me.whereareiam.anvil.tooling.api.observation.type.ObservationTone;
import me.whereareiam.anvil.tooling.extension.api.observation.scoped.player.PlayerCapabilityObservation;
import org.jetbrains.annotations.NotNull;

/**
 * Reads connection state through the current player's Session capability.
 */
final class PlayerConnectionObservation extends PlayerCapabilityObservation<Session> {
	PlayerConnectionObservation() {
		super(Session.class, ObservationDefinition.builder().id("anvil.session.connection").displayName("Connection").build());
	}

	@Override
	public @NotNull ObservationValue observe(@NotNull SimulatedPlayer player, @NotNull Session session) {
		boolean connected = session.state().connected();
		return ObservationValue.builder().text(connected ? "Connected" : "Disconnected")
				.tone(connected ? ObservationTone.SUCCESS : ObservationTone.WARNING).build();
	}
}
