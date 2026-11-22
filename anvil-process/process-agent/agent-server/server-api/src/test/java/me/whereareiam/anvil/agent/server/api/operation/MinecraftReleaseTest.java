package me.whereareiam.anvil.agent.server.api.operation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinecraftReleaseTest {
	@Test
	void holdsAReleaseWithinItsRangeFromTheFirstUntilBeforeTheLast() {
		assertTrue(MinecraftRelease.within("1.21.1", "1.21.1", "1.21.11"));
		assertTrue(MinecraftRelease.within("1.21.10", "1.21.1", "1.21.11"));
		assertFalse(MinecraftRelease.within("1.21.11", "1.21.1", "1.21.11"));
		assertFalse(MinecraftRelease.within("1.20.6", "1.21.1", "1.21.11"));
	}

	@Test
	void comparesEachPartAsANumberAndAMissingPartAsNought() {
		assertTrue(MinecraftRelease.since("1.21.11", "1.21.2"));
		assertTrue(MinecraftRelease.since("26.1", "1.21.11"));
		assertTrue(MinecraftRelease.since("1.21", "1.21.0"));
		assertFalse(MinecraftRelease.since("1.21", "1.21.1"));
	}

	@Test
	void refusesAVersionThatIsNotARelease() {
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> MinecraftRelease.since("1.21-pre1", "1.21"));

		assertEquals("Not a Minecraft release: 1.21-pre1", failure.getMessage());
	}
}
