package me.whereareiam.anvil.capability.sounds.model;

import me.whereareiam.anvil.capability.sounds.type.SoundCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeardSoundTest {
	@Test
	void readsAKeyWithoutNamespaceAsMinecrafts() {
		HeardSound levelUp = sound("minecraft:entity.player.levelup");

		assertTrue(levelUp.is("entity.player.levelup"));
		assertTrue(levelUp.is("minecraft:entity.player.levelup"));
		assertFalse(levelUp.is("myplugin:entity.player.levelup"));
		assertFalse(levelUp.is("entity.player.hurt"));
	}

	@Test
	void matchesAPluginsSoundOnlyByItsNamespacedKey() {
		HeardSound alert = sound("myplugin:alert");

		assertTrue(alert.is("myplugin:alert"));
		assertFalse(alert.is("alert"));
	}

	private static HeardSound sound(String key) {
		return HeardSound.builder()
				.key(key)
				.category(SoundCategory.PLAYERS)
				.volume(1)
				.pitch(1)
				.position(new SoundPosition(0.5, 64, 0.5))
				.build();
	}
}
