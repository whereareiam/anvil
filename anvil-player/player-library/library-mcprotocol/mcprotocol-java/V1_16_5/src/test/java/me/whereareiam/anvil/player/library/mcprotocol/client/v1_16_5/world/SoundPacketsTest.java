package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.world;

import com.github.steveice10.mc.protocol.MinecraftConstants;
import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.world.sound.BuiltinSound;
import com.github.steveice10.mc.protocol.data.game.world.sound.CustomSound;
import com.github.steveice10.mc.protocol.data.game.world.sound.SoundCategory;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerEntitySoundEffectPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.world.ServerPlayBuiltinSoundPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.world.ServerPlaySoundPacket;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSound;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSoundEntity;
import me.whereareiam.anvil.edition.java.protocol.sound.type.SoundSource;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SoundPacketsTest {
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftConstants.PROTOCOL_VERSION);

	private final SoundPackets packets = new SoundPackets(REGISTRIES);

	@Test
	void decodesBuiltInAndNamedSoundsAtAPosition() {
		assertEquals(ClientboundSound.builder()
				.sound(Key.minecraft("entity.player.levelup"))
				.source(SoundSource.PLAYERS)
				.position(new Vec3d(1.5D, 64D, -2D))
				.volume(1F)
				.pitch(2F)
				.build(), packets.decode(new ServerPlayBuiltinSoundPacket(BuiltinSound.ENTITY_PLAYER_LEVELUP,
				SoundCategory.PLAYER, 1.5D, 64D, -2D, 1F, 2F)));
		assertEquals(ClientboundSound.builder()
				.sound(Key.of("example", "alert"))
				.source(SoundSource.RECORDS)
				.position(new Vec3d(0D, 70D, 0D))
				.volume(0.5F)
				.pitch(1F)
				.build(), packets.decode(new ServerPlaySoundPacket(new CustomSound("example:alert"),
				SoundCategory.RECORD, 0D, 70D, 0D, 0.5F, 1F)));
	}

	@Test
	void namesTheSoundFollowingAnEntityByTheRegistryDataAndRefusesAnUnknownId() {
		int levelUp = MagicValues.value(Integer.class, BuiltinSound.ENTITY_PLAYER_LEVELUP);

		assertEquals(ClientboundSoundEntity.builder()
				.sound(Key.minecraft("entity.player.levelup"))
				.source(SoundSource.MASTER)
				.entityId(new EntityId(42))
				.volume(1F)
				.pitch(0.5F)
				.build(), packets.decode(new ServerEntitySoundEffectPacket(levelUp, SoundCategory.MASTER, 42, 1F,
				0.5F)));
		IllegalStateException failure = assertThrows(IllegalStateException.class, () -> packets.decode(
				new ServerEntitySoundEffectPacket(999999, SoundCategory.MASTER, 42, 1F, 1F)));
		assertEquals("Protocol 754 has no entry 999999 in minecraft:sound_event", failure.getMessage());
	}
}
