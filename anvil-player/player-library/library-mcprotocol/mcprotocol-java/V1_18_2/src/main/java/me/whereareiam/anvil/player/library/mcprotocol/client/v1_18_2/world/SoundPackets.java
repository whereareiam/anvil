package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world;

import com.github.steveice10.mc.protocol.data.game.level.sound.BuiltinSound;
import com.github.steveice10.mc.protocol.data.game.level.sound.CustomSound;
import com.github.steveice10.mc.protocol.data.game.level.sound.Sound;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundSoundEntityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundCustomSoundPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundSoundPacket;
import com.github.steveice10.packetlib.packet.Packet;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSound;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSoundEntity;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Sounds of the MCProtocolLib 1.18.2 release, which has three sound packets: a built-in sound at a position by
 * registry ID, a named sound at a position, both reported as a sound at a position, and a built-in sound following an
 * entity by registry ID, which the registry data of the release's protocol names. None of them carries a seed.
 */
@RequiredArgsConstructor
public final class SoundPackets extends SoundTranslation {
	private final @NotNull RegistryTranslator registries;

	@Override
	public @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		if (packet instanceof ClientboundSoundPacket sound)
			return ClientboundSound.builder()
					.sound(Key.parse(key(sound.getSound().getName())))
					.source(source(sound.getCategory()))
					.position(new Vec3d(sound.getX(), sound.getY(), sound.getZ()))
					.volume(sound.getVolume())
					.pitch(sound.getPitch())
					.build();
		if (packet instanceof ClientboundCustomSoundPacket sound)
			return ClientboundSound.builder()
					.sound(Key.parse(key(name(sound.getSound()))))
					.source(source(sound.getCategory()))
					.position(new Vec3d(sound.getX(), sound.getY(), sound.getZ()))
					.volume(sound.getVolume())
					.pitch(sound.getPitch())
					.build();
		if (!(packet instanceof ClientboundSoundEntityPacket sound)) return null;

		return ClientboundSoundEntity.builder()
				.sound(registries.key(VanillaRegistry.SOUND_EVENT, sound.getSoundId()))
				.source(source(sound.getSoundCategory()))
				.entityId(new EntityId(sound.getEntityId()))
				.volume(sound.getVolume())
				.pitch(sound.getPitch())
				.build();
	}

	/**
	 * Names a sound of the named-sound packet, which this release's sound interface leaves to its two kinds.
	 */
	private static String name(Sound sound) {
		return sound instanceof BuiltinSound builtin ? builtin.getName() : ((CustomSound) sound).getName();
	}
}
