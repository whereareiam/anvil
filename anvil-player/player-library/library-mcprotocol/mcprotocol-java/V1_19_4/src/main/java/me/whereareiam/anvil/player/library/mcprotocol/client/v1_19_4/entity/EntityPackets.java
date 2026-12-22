package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.entity;

import com.github.steveice10.mc.protocol.data.game.entity.type.EntityType;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddExperienceOrbPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddPlayerPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.inventory.ItemTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Entities of the MCProtocolLib 1.19.4 release, which spawns mobs and paintings through the entity packet and keeps
 * packets of their own only for players and experience orbs; the translation reports each of them as an added entity,
 * an orb facing no direction and without a unique ID.
 */
public final class EntityPackets extends EntityTranslation {
	private static final float NO_DIRECTION = 0;

	/**
	 * Creates the translation of the release's entities.
	 */
	public EntityPackets(
			@NotNull ComponentTranslator text,
			@NotNull ItemTranslator items,
			@NotNull RegistryTranslator registries
	) {
		super(EntityDataTable.LAYOUT, text, items, registries);
	}

	@Override
	protected @Nullable ClientboundPacket decodeSpawn(@NotNull Packet packet) {
		return switch (packet) {
			case ClientboundAddEntityPacket add ->
					added(add.getEntityId(), add.getType(), ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(new Vec3d(add.getX(), add.getY(), add.getZ()))
							.yaw(add.getYaw())
							.pitch(add.getPitch()));
			case ClientboundAddPlayerPacket add ->
					added(add.getEntityId(), EntityType.PLAYER, ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(new Vec3d(add.getX(), add.getY(), add.getZ()))
							.yaw(add.getYaw())
							.pitch(add.getPitch()));
			case ClientboundAddExperienceOrbPacket orb ->
					added(orb.getEntityId(), EntityType.EXPERIENCE_ORB, ClientboundAddEntity.builder()
							.position(new Vec3d(orb.getX(), orb.getY(), orb.getZ()))
							.yaw(NO_DIRECTION)
							.pitch(NO_DIRECTION));
			default -> null;
		};
	}
}
