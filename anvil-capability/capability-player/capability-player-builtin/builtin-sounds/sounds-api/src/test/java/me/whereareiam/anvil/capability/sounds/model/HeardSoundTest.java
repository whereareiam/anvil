package me.whereareiam.anvil.capability.sounds.model;

import me.whereareiam.anvil.capability.sounds.type.SoundCategory;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeardSoundTest {
	@Test
	void matchesAMinecraftSoundOnlyInItsNamespace() {
		HeardSound levelUp = sound(Key.minecraft("entity.player.levelup"));

		assertTrue(levelUp.is(Key.minecraft("entity.player.levelup")));
		assertFalse(levelUp.is(Key.of("myplugin", "entity.player.levelup")));
		assertFalse(levelUp.is(Key.minecraft("entity.player.hurt")));
	}

	@Test
	void matchesAPluginsSoundOnlyByItsNamespacedKey() {
		HeardSound alert = sound(Key.of("myplugin", "alert"));

		assertTrue(alert.is(Key.of("myplugin", "alert")));
		assertFalse(alert.is(Key.minecraft("alert")));
	}

	private static HeardSound sound(Key key) {
		return HeardSound.builder()
				.key(key)
				.category(SoundCategory.PLAYERS)
				.volume(1)
				.pitch(1)
				.position(new SoundPosition(0.5, 64, 0.5))
				.build();
	}
}
