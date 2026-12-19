package me.whereareiam.anvil.capability.commands.type;

import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ArgumentParserTest {
	@Test
	void findsAParserByTheKeyTheServerNamesItBy() {
		assertEquals(ArgumentParser.STRING, ArgumentParser.of(Key.of("brigadier", "string")));
		assertEquals(ArgumentParser.INTEGER, ArgumentParser.of(Key.parse("brigadier:integer")));
	}

	@Test
	void namesEveryKnownParserByItsOwnKey() {
		for (ArgumentParser parser : ArgumentParser.values()) {
			if (parser == ArgumentParser.OTHER) continue;

			assertEquals(parser, ArgumentParser.of(parser.key()));
		}
	}

	@Test
	void readsAParserItDoesNotKnowAsOtherWithoutAKey() {
		assertEquals(ArgumentParser.OTHER, ArgumentParser.of(Key.of("example", "colour")));
		assertEquals(ArgumentParser.OTHER, ArgumentParser.of(Key.minecraft("string")));
		assertNull(ArgumentParser.OTHER.key());
	}
}
