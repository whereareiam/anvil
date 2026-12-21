package me.whereareiam.anvil.capability.movement.java.physics.player;

import me.whereareiam.anvil.capability.movement.java.physics.TestClient;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerState;
import me.whereareiam.anvil.capability.movement.model.MovementInput;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeSnapshot;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateAttributes;
import me.whereareiam.anvil.edition.java.protocol.type.player.GameMode;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks the player's pose and the dimensions it gives.
 */
class PoseTest {
	@Test
	void crouchesWhileSneakingAndStandsUpAfter() {
		PlayerSimulation player = new TestClient("1.21.11").join().load(0, 0).floor(0, 15, 64, 0, 15, Key.minecraft("stone"))
				.send().simulation(8.5, 65.0, 8.5);

		player.tick(MovementInput.builder().sneak(true).build());
		assertEquals(1.5F, player.body().placement().dimensions().height());
		assertEquals(1.27F, player.body().placement().dimensions().eyeHeight());

		player.tick(MovementInput.NONE);
		assertEquals(1.8F, player.body().placement().dimensions().height());
	}

	@Test
	void crawlsWhereItCannotEvenCrouch() {
		PlayerSimulation player = new TestClient("1.21.11").join().load(0, 0).floor(0, 15, 64, 0, 15, Key.minecraft("stone"))
				.floor(0, 15, 66, 0, 15, Key.minecraft("stone")).send().simulation(8.5, 65.0, 8.5);

		player.tick(MovementInput.NONE);

		assertEquals(0.6F, player.body().placement().dimensions().height());
		assertEquals(0.4F, player.body().placement().dimensions().eyeHeight());
	}

	@Test
	void growsWithTheScaleTheServerSets() {
		TestClient client = new TestClient("1.21.11").join().load(0, 0).floor(0, 15, 64, 0, 15, Key.minecraft("stone")).send();
		PlayerState state = client.state(GameMode.SURVIVAL);
		PlayerSimulation player = client.simulation(state, 8.5, 65.0, 8.5);
		state.attributes(new ClientboundUpdateAttributes(TestClient.ENTITY_ID,
				List.of(new AttributeSnapshot(Key.minecraft("scale"), 2.0, List.of()))));

		player.tick(MovementInput.NONE);

		assertEquals(1.2F, player.body().placement().dimensions().width());
		assertEquals(3.6F, player.body().placement().dimensions().height());
		assertEquals(3.6F, (float) (player.body().placement().box().maxY - player.body().placement().box().minY));
	}
}
