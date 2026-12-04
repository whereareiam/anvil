package me.whereareiam.anvil.capability.overlays.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TitleTest {
	@Test
	void findsTextInTheTitleOrTheSubtitle() {
		Title title = Title.builder().title("Round 2").subtitle("Fight!").stayTicks(70).build();

		assertTrue(title.contains("Round"));
		assertTrue(title.contains("Fight"));
		assertFalse(title.contains("Round 2 Fight"));
		assertFalse(title.contains("Round 3"));
	}

	@Test
	void findsNothingInTheSubtitleTheServerLeftEmpty() {
		Title title = Title.builder().title("Welcome").subtitle("").build();

		assertTrue(title.contains("Welcome"));
		assertFalse(title.contains("Fight"));
	}
}
