package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity;

import com.github.steveice10.mc.protocol.data.game.entity.metadata.EntityMetadata;
import com.github.steveice10.mc.protocol.data.game.entity.metadata.ItemStack;
import com.github.steveice10.mc.protocol.data.game.entity.metadata.Position;
import com.github.steveice10.mc.protocol.data.game.entity.type.EntityType;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerJoinGamePacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerRespawnPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityMetadataPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityPositionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityPositionRotationPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityRotationPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntitySetPassengersPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityTeleportPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityVelocityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.spawn.ServerSpawnEntityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.spawn.ServerSpawnExpOrbPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.spawn.ServerSpawnLivingEntityPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.spawn.ServerSpawnPaintingPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.spawn.ServerSpawnPlayerPacket;
import com.github.steveice10.packetlib.packet.Packet;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundRemoveEntities;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundSetPassengers;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomName;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomNameVisible;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityDataValue;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.model.SharedFlags;
import me.whereareiam.anvil.edition.java.protocol.entity.model.ShownItem;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityPos;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityPosRot;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityRot;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundSetEntityMotion;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundTeleportEntity;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.EntityDataLayout;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.type.EntityDataField;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.ItemTranslator;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entities of the MCProtocolLib releases from 1.16.5 until 1.17.1, which spawn objects, mobs, players, paintings and
 * experience orbs through packets of their own; the translation reports each of them as an added entity, a painting at
 * the corner of the block it hangs at and facing no direction, as it does an orb, which has no unique ID either.
 * Teleports place and turn an entity absolutely. The wire carries a velocity in 1/8000 blocks per tick, which the
 * library already divides into blocks per tick, so the motion carries its values as they are. Each release's
 * {@code EntityPackets} reads the removal, whose packet Minecraft 1.17 renamed, and names the entity data layout of its
 * release.
 *
 * <p>Entity data is decoded by the entity's type through the release's {@link EntityDataLayout}, so each session
 * decodes through a translation of its own: it remembers the type of every entity the session added until the server
 * removes the entity, and forgets them all when the player joins a level or respawns, which the connection translation
 * reports. Packets of one session arrive on one thread.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class EntityTranslation implements PacketTranslation<Packet> {
	private static final float NO_DIRECTION = 0;

	private final Map<Integer, EntityType> types = new HashMap<>();
	private final @NotNull EntityDataLayout<EntityType> layout;

	private final @NotNull ComponentTranslator text;
	private final @NotNull ItemTranslator items;
	private final @NotNull RegistryTranslator registries;

	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(
				ClientboundAddEntity.class,
				ClientboundMoveEntityPos.class,
				ClientboundMoveEntityPosRot.class,
				ClientboundMoveEntityRot.class,
				ClientboundTeleportEntity.class,
				ClientboundSetEntityMotion.class,
				ClientboundSetEntityData.class,
				ClientboundSetPassengers.class,
				ClientboundRemoveEntities.class
		);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		return switch (packet) {
			case ServerJoinGamePacket ignored -> forget();
			case ServerRespawnPacket ignored -> forget();
			case ServerEntityPositionPacket move -> ClientboundMoveEntityPos.builder()
					.entityId(new EntityId(move.getEntityId()))
					.delta(new Vec3d(move.getMoveX(), move.getMoveY(), move.getMoveZ()))
					.build();
			case ServerEntityPositionRotationPacket move -> ClientboundMoveEntityPosRot.builder()
					.entityId(new EntityId(move.getEntityId()))
					.delta(new Vec3d(move.getMoveX(), move.getMoveY(), move.getMoveZ()))
					.yaw(move.getYaw())
					.pitch(move.getPitch())
					.build();
			case ServerEntityRotationPacket turn ->
					new ClientboundMoveEntityRot(new EntityId(turn.getEntityId()), turn.getYaw(), turn.getPitch());
			case ServerEntityTeleportPacket teleport -> ClientboundTeleportEntity.builder()
					.entityId(new EntityId(teleport.getEntityId()))
					.position(new Vec3d(teleport.getX(), teleport.getY(), teleport.getZ()))
					.yaw(teleport.getYaw())
					.pitch(teleport.getPitch())
					.relatives(Set.of())
					.build();
			case ServerEntityVelocityPacket motion -> new ClientboundSetEntityMotion(new EntityId(motion.getEntityId()),
					new Vec3d(motion.getMotionX(), motion.getMotionY(), motion.getMotionZ()));
			case ServerEntityMetadataPacket data -> data(data.getEntityId(), data.getMetadata());
			case ServerEntitySetPassengersPacket passengers -> new ClientboundSetPassengers(
					new EntityId(passengers.getEntityId()),
					Arrays.stream(passengers.getPassengerIds()).mapToObj(EntityId::new).toList());
			default -> spawned(packet);
		};
	}

	private @Nullable ClientboundPacket spawned(Packet packet) {
		return switch (packet) {
			case ServerSpawnEntityPacket add ->
					added(add.getEntityId(), add.getType(), ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(new Vec3d(add.getX(), add.getY(), add.getZ()))
							.yaw(add.getYaw())
							.pitch(add.getPitch()));
			case ServerSpawnLivingEntityPacket add ->
					added(add.getEntityId(), add.getType(), ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(new Vec3d(add.getX(), add.getY(), add.getZ()))
							.yaw(add.getYaw())
							.pitch(add.getPitch()));
			case ServerSpawnPlayerPacket add ->
					added(add.getEntityId(), EntityType.PLAYER, ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(new Vec3d(add.getX(), add.getY(), add.getZ()))
							.yaw(add.getYaw())
							.pitch(add.getPitch()));
			case ServerSpawnPaintingPacket add ->
					added(add.getEntityId(), EntityType.PAINTING, ClientboundAddEntity.builder()
							.uniqueId(add.getUuid())
							.position(corner(add.getPosition()))
							.yaw(NO_DIRECTION)
							.pitch(NO_DIRECTION));
			case ServerSpawnExpOrbPacket orb ->
					added(orb.getEntityId(), EntityType.EXPERIENCE_ORB, ClientboundAddEntity.builder()
							.position(new Vec3d(orb.getX(), orb.getY(), orb.getZ()))
							.yaw(NO_DIRECTION)
							.pitch(NO_DIRECTION));
			default -> decodeRemoval(packet);
		};
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}

	/**
	 * Reads the release's packet that removes entities.
	 *
	 * @param packet a packet the release received
	 * @return the removed entities, or {@code null} when the packet removes none
	 */
	protected abstract @Nullable ClientboundPacket decodeRemoval(@NotNull Packet packet);

	/**
	 * Forgets the types of removed entities and reports their removal.
	 *
	 * @param entityIds the protocol IDs of the removed entities
	 * @return the removed entities
	 */
	protected final @NotNull ClientboundRemoveEntities removed(int @NotNull [] entityIds) {
		for (int entityId : entityIds) types.remove(entityId);
		return new ClientboundRemoveEntities(Arrays.stream(entityIds).mapToObj(EntityId::new).toList());
	}

	/**
	 * Forgets every entity type of the level the player leaves; the connection translation reports the packet.
	 */
	private @Nullable ClientboundPacket forget() {
		types.clear();
		return null;
	}

	private ClientboundAddEntity added(
			int entityId,
			@NotNull EntityType type,
			@NotNull ClientboundAddEntity.ClientboundAddEntityBuilder spawn
	) {
		types.put(entityId, type);
		return spawn.entityId(new EntityId(entityId)).type(registries.entityType(type)).build();
	}

	private ClientboundSetEntityData data(int entityId, EntityMetadata[] metadata) {
		EntityType type = types.get(entityId);
		List<EntityDataValue> values = new ArrayList<>();
		for (EntityMetadata entry : metadata) {
			EntityDataField field = layout.field(type, entry.getId());
			EntityDataValue value = field == null ? null : value(field, entry);
			if (value != null) values.add(value);
		}

		return new ClientboundSetEntityData(new EntityId(entityId), List.copyOf(values));
	}

	/**
	 * Places a painting at the corner of the block it hangs at.
	 */
	private static Vec3d corner(Position block) {
		return new Vec3d(block.getX(), block.getY(), block.getZ());
	}

	/**
	 * Reads the value an index carries; a value of another kind than the table names, which only a server of another
	 * release sends, is left out. These releases decode an absent custom name as {@code null} rather than as an empty
	 * optional, and have no displays, so no index carries a display's text.
	 */
	private @Nullable EntityDataValue value(EntityDataField field, EntityMetadata entry) {
		return switch (field) {
			case SHARED_FLAGS -> entry.getValue() instanceof Byte flags ? SharedFlags.of(flags) : null;
			case CUSTOM_NAME -> customName(entry);
			case CUSTOM_NAME_VISIBLE -> entry.getValue() instanceof Boolean visible ? new CustomNameVisible(visible) : null;
			case SHOWN_ITEM -> shownItem(entry);
			case DISPLAY_TEXT -> null;
		};
	}

	private @Nullable CustomName customName(EntityMetadata entry) {
		return switch (entry.getValue()) {
			case null -> new CustomName(null);
			case Component component -> new CustomName(text.translate(component).plain());
			default -> null;
		};
	}

	private @Nullable ShownItem shownItem(EntityMetadata entry) {
		return switch (entry.getValue()) {
			case null -> new ShownItem(items.item(null));
			case ItemStack stack -> new ShownItem(items.item(stack));
			default -> null;
		};
	}
}
