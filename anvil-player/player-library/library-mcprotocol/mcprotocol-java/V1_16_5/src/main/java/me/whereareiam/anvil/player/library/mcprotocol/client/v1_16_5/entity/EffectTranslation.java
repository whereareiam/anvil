package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity;

import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityEffectPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityRemoveEffectPacket;
import com.github.steveice10.packetlib.packet.Packet;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The effects of entities in the MCProtocolLib releases from 1.16.5 until 1.17.1, which number their effects and read
 * each number into the library's effect. The libraries map an effect back to its number differently, so each release's
 * {@code EffectPackets} gives an effect's number, which the registry data of the release's protocol names.
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class EffectTranslation implements PacketTranslation<Packet> {
	private final @NotNull RegistryTranslator registries;

	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundUpdateMobEffect.class, ClientboundRemoveMobEffect.class);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		return switch (packet) {
			case ServerEntityEffectPacket update -> ClientboundUpdateMobEffect.builder()
					.entityId(new EntityId(update.getEntityId()))
					.effect(registries.key(VanillaRegistry.MOB_EFFECT, id(update.getEffect())))
					.amplifier(update.getAmplifier())
					.duration(update.getDuration())
					.build();
			case ServerEntityRemoveEffectPacket removal ->
					new ClientboundRemoveMobEffect(new EntityId(removal.getEntityId()),
							registries.key(VanillaRegistry.MOB_EFFECT, id(removal.getEffect())));
			default -> null;
		};
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}

	/**
	 * Returns the number the packet carried for an effect of the release.
	 *
	 * @param effect the library's effect
	 * @return the effect's numeric ID in the protocol's mob effect registry
	 */
	protected abstract int id(@NotNull Effect effect);
}
