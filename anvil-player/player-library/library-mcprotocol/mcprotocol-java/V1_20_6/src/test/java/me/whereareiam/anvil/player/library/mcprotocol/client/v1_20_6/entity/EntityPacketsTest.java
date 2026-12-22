package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundRemoveEntities;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundSetPassengers;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomName;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomNameVisible;
import me.whereareiam.anvil.edition.java.protocol.entity.model.DisplayText;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.model.SharedFlags;
import me.whereareiam.anvil.edition.java.protocol.entity.model.ShownItem;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityPos;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityPosRot;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundMoveEntityRot;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundSetEntityMotion;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundTeleportEntity;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.TextTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ComponentItemTranslator;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodecHelper;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.MetadataType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.BooleanEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ObjectEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundStartConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityMotionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetPassengersPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.spawn.ClientboundAddExperienceOrbPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EntityPacketsTest {
	private static final UUID STAND = new UUID(0, 7);

	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftCodec.CODEC.getProtocolVersion());

	private final EntityPackets packets =
			new EntityPackets(new TextTranslator(), new ComponentItemTranslator(new TextTranslator()), REGISTRIES);

	@Test
	void decodesSpawnsWithTheNamespacedTypeAndOrbsWithoutUniqueIdOrDirection() {
		assertEquals(ClientboundAddEntity.builder().entityId(new EntityId(7)).uniqueId(STAND)
				.type(me.whereareiam.anvil.player.api.model.Key.minecraft("armor_stand"))
						.position(new Vec3d(1.5, 64, -2.5)).yaw(90).pitch(10).build(),
				packets.decode(new ClientboundAddEntityPacket(7, STAND, EntityType.ARMOR_STAND, 1.5, 64, -2.5, 90, 10,
						45)));
		assertEquals(ClientboundAddEntity.builder().entityId(new EntityId(8)).uniqueId(new UUID(0, 8))
						.type(me.whereareiam.anvil.player.api.model.Key.minecraft("text_display")).position(new Vec3d(0, 66, 0)).build(),
				packets.decode(new ClientboundAddEntityPacket(8, new UUID(0, 8), EntityType.TEXT_DISPLAY, 0, 66, 0, 0,
						0, 0)));
		assertEquals(ClientboundAddEntity.builder().entityId(new EntityId(9))
				.type(me.whereareiam.anvil.player.api.model.Key.minecraft("experience_orb"))
				.position(new Vec3d(1, 2, 3)).build(),
				packets.decode(new ClientboundAddExperienceOrbPacket(9, 1, 2, 3, 5)));
	}

	@Test
	void decodesTheValuesEveryEntityKeepsAndLeavesOutWhatItsTypeDoesNotKeep() {
		add(7, EntityType.ARMOR_STAND);

		assertEquals(new ClientboundSetEntityData(new EntityId(7), List.of(
				SharedFlags.builder().onFire(true).sneaking(true).invisible(true).glowing(true).build(),
				new CustomName("Alice: hello"),
				new CustomNameVisible(true)
		)), packets.decode(data(7,
				new ByteEntityMetadata(0, MetadataType.BYTE, (byte) 0x63),
				new ObjectEntityMetadata<>(2, MetadataType.OPTIONAL_CHAT,
						Optional.of(Component.text("Alice: ").append(Component.text("hello")))),
				new BooleanEntityMetadata(3, MetadataType.BOOLEAN, true),
				new BooleanEntityMetadata(5, MetadataType.BOOLEAN, true),
				new ObjectEntityMetadata<>(8, MetadataType.ITEM, new ItemStack(1, 1)),
				new ObjectEntityMetadata<>(23, MetadataType.CHAT, Component.text("not a display"))
		)));
	}

	@Test
	void decodesTheItemOfADroppedItemWithEveryOtherFlagAndARemovedName() {
		add(8, EntityType.ITEM);

		assertEquals(new ClientboundSetEntityData(new EntityId(8), List.of(
				SharedFlags.builder().sprinting(true).swimming(true).gliding(true).build(),
				new CustomName(null),
				new CustomNameVisible(false),
				new ShownItem(me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack.of(871, 3))
		)), packets.decode(data(8,
				new ByteEntityMetadata(0, MetadataType.BYTE, (byte) 0x9C),
				new ObjectEntityMetadata<>(2, MetadataType.OPTIONAL_CHAT, Optional.empty()),
				new BooleanEntityMetadata(3, MetadataType.BOOLEAN, false),
				new ObjectEntityMetadata<>(8, MetadataType.ITEM, new ItemStack(871, 3))
		)));
		assertEquals(new ClientboundSetEntityData(new EntityId(8), List.of(new ShownItem(null))),
				packets.decode(data(8, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null))));
	}

	@Test
	void decodesTheTextOfATextDisplayAndTheItemOfAnItemDisplay() {
		add(9, EntityType.TEXT_DISPLAY);
		add(10, EntityType.ITEM_DISPLAY);

		assertEquals(new ClientboundSetEntityData(new EntityId(9), List.of(new DisplayText("bubble"))), packets.decode(data(9,
				new ObjectEntityMetadata<>(23, MetadataType.CHAT, Component.text("bubble")))));
		assertEquals(new ClientboundSetEntityData(new EntityId(10), List.of(
				new ShownItem(me.whereareiam.anvil.edition.java.protocol.inventory.model.ItemStack.of(40, 1))
		)), packets.decode(data(10,
				new ObjectEntityMetadata<>(23, MetadataType.ITEM, new ItemStack(40, 1)),
				new ObjectEntityMetadata<>(8, MetadataType.INT, 0)
		)));
	}

	@Test
	void decodesOnlyTheValuesEveryEntityKeepsForAnEntityTheSessionNeverAdded() {
		assertEquals(new ClientboundSetEntityData(new EntityId(42), List.of(SharedFlags.builder().sneaking(true).build())),
				packets.decode(data(42,
						new ByteEntityMetadata(0, MetadataType.BYTE, (byte) 0x02),
						new ObjectEntityMetadata<>(8, MetadataType.ITEM, new ItemStack(871, 3))
				)));
	}

	@Test
	void leavesOutAValueOfAnotherKindThanTheTableNames() {
		add(9, EntityType.TEXT_DISPLAY);

		assertEquals(new ClientboundSetEntityData(new EntityId(9), List.of()), packets.decode(data(9,
				new ObjectEntityMetadata<>(23, MetadataType.ITEM, new ItemStack(40, 1)),
				new BooleanEntityMetadata(0, MetadataType.BOOLEAN, true)
		)));
	}

	@Test
	void forgetsTheTypeOfARemovedEntityAndOfEveryEntityOfALevelThePlayerLeaves() {
		add(7, EntityType.ITEM);
		add(8, EntityType.ITEM);
		add(9, EntityType.ITEM);
		ClientboundSetEntityDataPacket item7 = data(7, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null));

		assertEquals(new ClientboundRemoveEntities(List.of(new EntityId(7))),
				packets.decode(new ClientboundRemoveEntitiesPacket(new int[]{7})));
		assertEquals(new ClientboundSetEntityData(new EntityId(7), List.of()), packets.decode(item7));
		assertEquals(List.of(new ShownItem(null)), decodeData(data(8, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null))));

		assertNull(packets.decode(new ClientboundRespawnPacket(null, false, false)));
		assertEquals(List.of(), decodeData(data(8, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null))));

		add(9, EntityType.ITEM);
		assertNull(packets.decode(new ClientboundStartConfigurationPacket()));
		assertEquals(List.of(), decodeData(data(9, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null))));

		add(9, EntityType.ITEM);
		assertNull(packets.decode(new ClientboundLoginPacket(42, false, new Key[0], 20, 10, 10, false, true, false, null,
				false)));
		assertEquals(List.of(), decodeData(data(9, new ObjectEntityMetadata<>(8, MetadataType.ITEM, null))));
	}

	@Test
	void decodesMovesTurnsAndAbsoluteTeleports() {
		assertEquals(ClientboundMoveEntityPos.builder().entityId(new EntityId(7)).delta(new Vec3d(0.5, -1, 0.25)).build(),
				packets.decode(new ClientboundMoveEntityPosPacket(7, 0.5, -1, 0.25, true)));
		assertEquals(ClientboundMoveEntityPosRot.builder().entityId(new EntityId(7)).delta(new Vec3d(1, 0, 0)).yaw(90).pitch(10)
				.build(),
				packets.decode(new ClientboundMoveEntityPosRotPacket(7, 1, 0, 0, 90, 10, true)));
		assertEquals(new ClientboundMoveEntityRot(new EntityId(7), 180, -10),
				packets.decode(new ClientboundMoveEntityRotPacket(7, 180, -10, true)));
		assertEquals(ClientboundTeleportEntity.builder().entityId(new EntityId(7)).position(new Vec3d(1, 2, 3)).yaw(15).pitch(5)
						.relatives(Set.of()).build(),
				packets.decode(new ClientboundTeleportEntityPacket(7, 1, 2, 3, 15, 5, true)));
	}

	@Test
	void decodesAVelocityInBlocksPerTickFromThe8000thsOfABlockTheWireCarries() {
		MinecraftCodecHelper helper = MinecraftCodec.CODEC.getHelperFactory().get();
		ByteBuf wire = Unpooled.buffer();
		helper.writeVarInt(wire, 7);
		wire.writeShort(4000);
		wire.writeShort(3360);
		wire.writeShort(-2000);

		assertEquals(new ClientboundSetEntityMotion(new EntityId(7), new Vec3d(0.5, 0.42, -0.25)),
				packets.decode(new ClientboundSetEntityMotionPacket(wire, helper)));
	}

	@Test
	void decodesPassengersAndRemovals() {
		assertEquals(new ClientboundSetPassengers(new EntityId(42), List.of(new EntityId(7), new EntityId(8))),
				packets.decode(new ClientboundSetPassengersPacket(42, new int[]{7, 8})));
		assertEquals(new ClientboundRemoveEntities(List.of(new EntityId(7), new EntityId(8))),
				packets.decode(new ClientboundRemoveEntitiesPacket(new int[]{7, 8})));
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesEveryEntityPacketOfTheRelease() {
		assertEquals(Set.of(
				ClientboundAddEntity.class,
				ClientboundMoveEntityPos.class,
				ClientboundMoveEntityPosRot.class,
				ClientboundMoveEntityRot.class,
				ClientboundTeleportEntity.class,
				ClientboundSetEntityMotion.class,
				ClientboundSetEntityData.class,
				ClientboundSetPassengers.class,
				ClientboundRemoveEntities.class
		), packets.packets());
	}

	private void add(int entityId, EntityType type) {
		packets.decode(new ClientboundAddEntityPacket(entityId, new UUID(0, entityId), type, 0, 0, 0, 0, 0, 0));
	}

	private List<?> decodeData(ClientboundSetEntityDataPacket packet) {
		return ((ClientboundSetEntityData) packets.decode(packet)).values();
	}

	private static ClientboundSetEntityDataPacket data(int entityId, EntityMetadata<?, ?>... metadata) {
		return new ClientboundSetEntityDataPacket(entityId, metadata);
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
