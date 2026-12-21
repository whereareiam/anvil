package me.whereareiam.anvil.capability.movement.java.physics.server;

import me.whereareiam.anvil.edition.java.protocol.packet.player.ClientboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.type.world.GameEventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerAbilitiesTest {
	private final PlayerAbilities abilities = new PlayerAbilities();

	@Test
	void followsTheAbilitiesOfTheGameModeTheServerSets() {
		abilities.gameEvent(new ClientboundGameEvent(GameEventType.CHANGE_GAME_MODE, 1.0F));
		assertTrue(abilities.mayFly());
		assertFalse(abilities.flying());

		abilities.gameEvent(new ClientboundGameEvent(GameEventType.CHANGE_GAME_MODE, 3.0F));
		assertTrue(abilities.isSpectator());
		assertTrue(abilities.flying());

		abilities.gameEvent(new ClientboundGameEvent(GameEventType.CHANGE_GAME_MODE, 0.0F));
		assertFalse(abilities.mayFly());
		assertFalse(abilities.flying());
	}

	@Test
	void takesTheAbilitiesTheServerSends() {
		abilities.update(ClientboundPlayerAbilities.builder().flying(true).mayFly(true).flyingSpeed(0.1F)
				.walkingSpeed(0.2F).build());

		assertTrue(abilities.flying());
		assertEquals(0.1F, abilities.flyingSpeed());
		assertEquals(0.2F, abilities.walkingSpeed());
	}
}
