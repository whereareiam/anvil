package me.whereareiam.anvil.api.process.model;

import me.whereareiam.anvil.api.process.type.BuildSelector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistributionTest {
	@Test
	void selectsOneExactBuildOrTheLatest() {
		Distribution pinned = Distribution.remote("1.21.11", "132");
		Distribution latest = Distribution.latest("1.21.11");

		assertEquals(BuildSelector.build("132"), pinned.build());
		assertFalse(pinned.isLatest());
		assertEquals("132", pinned.build().toString());
		assertTrue(latest.isLatest());
		assertEquals("latest", latest.build().toString());
	}

	@Test
	void treatsTheTextLatestAsAnOrdinaryBuildIdentifier() {
		assertFalse(Distribution.remote("1.21.11", "latest").isLatest());
	}

	@Test
	void refusesABlankBuildIdentifier() {
		assertThrows(IllegalArgumentException.class, () -> Distribution.remote("1.21.11", " "));
	}
}
