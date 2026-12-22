package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world;

import com.github.steveice10.mc.protocol.codec.MinecraftCodec;
import com.github.steveice10.mc.protocol.data.game.level.sound.BuiltinSound;
import com.github.steveice10.mc.protocol.data.game.level.sound.CustomSound;
import com.github.steveice10.mc.protocol.data.game.level.sound.SoundCategory;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundKeepAlivePacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundSoundEntityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundCustomSoundPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundSoundPacket;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSound;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSoundEntity;
import me.whereareiam.anvil.edition.java.protocol.sound.type.SoundSource;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.ReleaseRegistries;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SoundPacketsTest {
	private static final RegistryTranslator REGISTRIES = new ReleaseRegistries(MinecraftCodec.CODEC.getProtocolVersion());

	private final SoundPackets packets = new SoundPackets(REGISTRIES);

	@Test
	void decodesABuiltInSoundAtAPositionByItsNamespacedKeyWithoutASeed() {
		ClientboundSoundPacket sound = new ClientboundSoundPacket(BuiltinSound.ENTITY_PLAYER_LEVELUP,
				SoundCategory.PLAYER, 1.5D, 64D, -2D, 1F, 2F);

		assertEquals(ClientboundSound.builder()
				.sound(Key.minecraft("entity.player.levelup"))
				.source(SoundSource.PLAYERS)
				.position(new Vec3d(1.5D, 64D, -2D))
				.volume(1F)
				.pitch(2F)
				.seed(0L)
				.build(), packets.decode(sound));
	}

	@Test
	void decodesANamedSoundAsASoundAtAPositionKeepingItsNamespaceOrAddingTheMinecraftOne() {
		ClientboundCustomSoundPacket alert = new ClientboundCustomSoundPacket(new CustomSound("example:alert"),
				SoundCategory.RECORD, 0D, 70D, 0D, 0.5F, 1F);
		ClientboundCustomSoundPacket toast = new ClientboundCustomSoundPacket(new CustomSound("ui.toast.in"),
				SoundCategory.MASTER, 0D, 70D, 0D, 1F, 1F);

		assertEquals(ClientboundSound.builder()
				.sound(Key.of("example", "alert"))
				.source(SoundSource.RECORDS)
				.position(new Vec3d(0D, 70D, 0D))
				.volume(0.5F)
				.pitch(1F)
				.build(), packets.decode(alert));
		assertEquals(Key.minecraft("ui.toast.in"), assertInstanceOf(ClientboundSound.class,
				packets.decode(toast)).sound());
	}

	@Test
	void decodesANamedSoundThatIsBuiltIn() {
		ClientboundCustomSoundPacket sound = new ClientboundCustomSoundPacket(BuiltinSound.BLOCK_NOTE_BLOCK_PLING,
				SoundCategory.BLOCK, 0D, 0D, 0D, 1F, 1F);

		assertEquals(Key.minecraft("block.note_block.pling"), assertInstanceOf(ClientboundSound.class,
				packets.decode(sound)).sound());
	}

	@Test
	void namesTheSoundFollowingAnEntityByTheRegistryDataAndRefusesAnUnknownId() {
		int pling = BuiltinSound.BLOCK_NOTE_BLOCK_PLING.ordinal();
		ClientboundSoundEntityPacket known = new ClientboundSoundEntityPacket(pling, SoundCategory.BLOCK, 42, 1F, 1F);
		ClientboundSoundEntityPacket unknown = new ClientboundSoundEntityPacket(BuiltinSound.VALUES.length,
				SoundCategory.HOSTILE, 42, 1F, 1F);

		assertEquals(ClientboundSoundEntity.builder()
				.sound(Key.minecraft("block.note_block.pling"))
				.source(SoundSource.BLOCKS)
				.entityId(new EntityId(42))
				.volume(1F)
				.pitch(1F)
				.build(), packets.decode(known));
		IllegalStateException failure = assertThrows(IllegalStateException.class, () -> packets.decode(unknown));
		assertEquals("Protocol 758 has no entry " + BuiltinSound.VALUES.length + " in minecraft:sound_event",
				failure.getMessage());
	}

	@Test
	void mapsEveryCategoryOfTheRelease() {
		List<SoundSource> sources = Arrays.stream(SoundCategory.values())
				.map(category -> new ClientboundSoundEntityPacket(0, category, 42, 1F, 1F))
				.map(sound -> assertInstanceOf(ClientboundSoundEntity.class, packets.decode(sound)).source())
				.toList();

		assertEquals(List.of(
				SoundSource.MASTER,
				SoundSource.MUSIC,
				SoundSource.RECORDS,
				SoundSource.WEATHER,
				SoundSource.BLOCKS,
				SoundSource.HOSTILE,
				SoundSource.NEUTRAL,
				SoundSource.PLAYERS,
				SoundSource.AMBIENT,
				SoundSource.VOICE
		), sources);
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesEverySoundPacketOfTheRelease() {
		assertEquals(Set.of(ClientboundSound.class, ClientboundSoundEntity.class), packets.packets());
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
