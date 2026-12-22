package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveMobEffectPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateMobEffectPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The effects of entities in the MCProtocolLib releases from 1.20.5 on, which number each effect by its ID in the
 * game's {@code minecraft:mob_effect} registry, which the library reads as the index of its {@link Effect} constant;
 * the registry data of the release's protocol names it ({@link RegistryTranslator}).
 */
@RequiredArgsConstructor
public final class EffectPackets implements PacketTranslation<Packet> {
	private final @NotNull RegistryTranslator registries;

	@Override
	public @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundUpdateMobEffect.class, ClientboundRemoveMobEffect.class);
	}

	@Override
	public @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		return switch (packet) {
			case ClientboundUpdateMobEffectPacket update -> ClientboundUpdateMobEffect.builder()
					.entityId(new EntityId(update.getEntityId()))
					.effect(registries.effect(update.getEffect()))
					.amplifier(update.getAmplifier())
					.duration(update.getDuration())
					.build();
			case ClientboundRemoveMobEffectPacket remove ->
					new ClientboundRemoveMobEffect(new EntityId(remove.getEntityId()),
							registries.effect(remove.getEffect()));
			default -> null;
		};
	}

	@Override
	public @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}
}
