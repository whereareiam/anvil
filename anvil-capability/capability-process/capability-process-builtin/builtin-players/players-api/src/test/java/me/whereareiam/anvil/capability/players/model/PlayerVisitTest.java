package me.whereareiam.anvil.capability.players.model;

import me.whereareiam.anvil.api.model.player.PlayerProfile;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerVisitTest {
	private static final PlayerVisit JOINED = PlayerVisit.builder()
			.profile(new PlayerProfile("Alice", new UUID(0, 1)))
			.joinedAt(Instant.ofEpochSecond(100))
			.build();

	@Test
	void hasNoLeavingTimeWhileThePlayerIsStillThere() {
		assertTrue(JOINED.leftAt().isEmpty());
	}

	@Test
	void reportsWhenThePlayerLeftAndKeepsTheRestOfTheVisit() {
		PlayerVisit left = JOINED.toBuilder().leftAt(Instant.ofEpochSecond(160)).build();

		assertEquals(Optional.of(Instant.ofEpochSecond(160)), left.leftAt());
		assertEquals(JOINED.profile(), left.profile());
		assertEquals(JOINED.joinedAt(), left.joinedAt());
		assertTrue(JOINED.leftAt().isEmpty());
	}
}
