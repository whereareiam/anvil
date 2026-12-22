package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.player;

import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundAttack;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundInteract;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundSwing;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundUseItem;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundUseItemOn;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.ValueTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.InteractAction;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Interaction of the MCProtocolLib releases from 1.20.5 until 26.1, whose item and block uses carry the block-change
 * sequence. Attacks and interactions share one entity packet, so an attack is sent as its attack action, which
 * carries neither a hand nor a point. Each release's {@code InteractionPackets} builds the item use, which gained the
 * view in Minecraft 1.21, and the block use, which gained the world border flag in Minecraft 1.21.2.
 */
public abstract class InteractionTranslation implements PacketTranslation<Packet> {
	/**
	 * The hand the library writes nowhere for an attack, which the vanilla protocol sends without one.
	 */
	private static final Hand ATTACK_HAND = Hand.MAIN_HAND;
	/**
	 * Whether the player sneaks while it attacks, which the protocol's attack does not tell.
	 */
	private static final boolean ATTACK_SNEAKING = false;

	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(
				ServerboundSwing.class,
				ServerboundUseItem.class,
				ServerboundUseItemOn.class,
				ServerboundInteract.class,
				ServerboundAttack.class
		);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		return null;
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return switch (packet) {
			case ServerboundSwing swing -> new ServerboundSwingPacket(ValueTranslator.hand(swing.hand()));
			case ServerboundUseItem use -> useItem(use);
			case ServerboundUseItemOn use -> useItemOn(use);
			case ServerboundInteract interact -> interact(interact);
			case ServerboundAttack attack -> new ServerboundInteractPacket(attack.entityId().value(),
					InteractAction.ATTACK, ATTACK_HAND, ATTACK_SNEAKING);
			default -> null;
		};
	}

	/**
	 * Builds the release's item use.
	 *
	 * @param use the item use to send
	 * @return the release's packet
	 */
	protected abstract @NotNull Packet useItem(@NotNull ServerboundUseItem use);

	/**
	 * Builds the release's block use.
	 *
	 * @param use the block use to send
	 * @return the release's packet
	 */
	protected abstract @NotNull Packet useItemOn(@NotNull ServerboundUseItemOn use);

	private static Packet interact(ServerboundInteract interact) {
		Hand hand = ValueTranslator.hand(interact.hand());
		return switch (interact.action()) {
			case INTERACT -> new ServerboundInteractPacket(interact.entityId().value(),
					InteractAction.INTERACT, hand, interact.sneaking());
			case INTERACT_AT -> {
				Vec3d point = interact.point() == null ? Vec3d.ZERO : interact.point();
				yield new ServerboundInteractPacket(interact.entityId().value(), InteractAction.INTERACT_AT,
						(float) point.x(), (float) point.y(), (float) point.z(), hand,
						interact.sneaking());
			}
		};
	}
}
