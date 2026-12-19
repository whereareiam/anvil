package me.whereareiam.anvil.player.library.mcprotocol.client.v26_3;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeSnapshot;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.ChunkPosition;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.LevelChunkSection;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.packet.configuration.ClientboundRegistryData;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.dialog.ClientboundShowDialog;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundEntityPositionSync;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundSetEntityMotion;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateAttributes;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundAttack;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundPunch;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundSwing;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundUseItem;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ClientboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ClientboundPlayerPosition;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundClientTickEnd;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerInput;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPos;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPosRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerStatusOnly;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.type.interaction.InteractionHand;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import net.kyori.adventure.key.Key;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.ChunkSection;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.DataPalette;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerSpawnInfo;
import org.geysermc.mcprotocollib.protocol.data.game.level.LightUpdateData;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityInfo;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateAttributesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerAbilitiesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPunchPacket;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McProtocolClientAdapterTest {
	private final PacketTable<Packet> packets = McProtocolClientAdapter.packets(PacketDemand.EVERY);

	@Test
	void isTheOnlyClientOfTheSegment() {
		List<Class<?>> clients = ServiceLoader.load(McProtocolClient.class).stream()
				.map(ServiceLoader.Provider::type)
				.<Class<?>>map(type -> type)
				.toList();

		assertEquals(List.of(McProtocolClientAdapter.class), clients);
	}

	@Test
	void speaksTheProtocolOfTheLoadedRelease() {
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		assertEquals(MinecraftCodec.CODEC.getProtocolVersion(), client.protocolNumber());
		assertEquals(777, client.protocolNumber());
		assertEquals(ClientSession.class, client.sessionType());
	}

	@Test
	void sendsAPunchEncodedThroughTheReleaseTableAndRefusesASwing() {
		List<Packet> sent = new ArrayList<>();
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		client.send(recording(sent), new ServerboundPunch());

		assertEquals(List.of(ServerboundPunchPacket.INSTANCE), sent);
		assertThrows(ProtocolUnavailableException.class,
				() -> client.send(recording(sent), new ServerboundSwing(InteractionHand.MAIN_HAND)));
	}

	@Test
	void sendsTheFlightThePlayerStartsOrStopsAsTheFlyingFlagOfTheAbilities() {
		List<Packet> sent = new ArrayList<>();
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		client.send(recording(sent), new ServerboundPlayerAbilities(true));
		client.send(recording(sent), new ServerboundPlayerAbilities(false));

		assertEquals(2, sent.size());
		assertTrue(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(0)).isFlying());
		assertFalse(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(1)).isFlying());
	}

	@Test
	void supportsThe26_1PacketsWithThisReleasesInteraction() {
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		assertTrue(client.supports(ClientboundAddEntity.class));
		assertTrue(client.supports(ClientboundEntityPositionSync.class));
		assertTrue(client.supports(ClientboundPlayerPosition.class));
		assertTrue(client.supports(ClientboundSystemChat.class));
		assertTrue(client.supports(ServerboundChat.class));
		assertTrue(client.supports(ServerboundMovePlayerPosRot.class));
		assertTrue(client.supports(ClientboundSetEntityMotion.class));
		assertTrue(client.supports(ClientboundUpdateAttributes.class));
		assertTrue(client.supports(ClientboundUpdateMobEffect.class));
		assertTrue(client.supports(ClientboundRemoveMobEffect.class));
		assertTrue(client.supports(ClientboundPlayerAbilities.class));
		assertTrue(client.supports(ServerboundClientTickEnd.class));
		assertTrue(client.supports(ServerboundPlayerAbilities.class));
		assertTrue(client.supports(ServerboundPlayerCommand.class));
		assertTrue(client.supports(ServerboundPlayerInput.class));
		assertTrue(client.supports(ServerboundMovePlayerPos.class));
		assertTrue(client.supports(ServerboundMovePlayerRot.class));
		assertTrue(client.supports(ServerboundMovePlayerStatusOnly.class));
		assertTrue(client.supports(ServerboundContainerClick.class));
		assertTrue(client.supports(ClientboundShowDialog.class));
		assertTrue(client.supports(ClientboundRegistryData.class));
		assertTrue(client.supports(ServerboundUseItem.class));
		assertTrue(client.supports(ServerboundAttack.class));
		assertTrue(client.supports(ServerboundPunch.class));
		assertFalse(client.supports(ServerboundSwing.class));
	}

	/**
	 * The release's packet table decodes chunk columns through the 1.21.11 chunk translation, which sizes a column by
	 * the level the connection's last respawn named.
	 */
	@Nested
	class Chunks {
		/**
		 * The registry sizes the library's section writer grows a section by; reading needs neither.
		 */
		private static final int BLOCK_STATES = 30_000;
		private static final int BIOMES = 64;

		@Test
		void skipsTheFluidCountEachSectionStartsWith() {
			ChunkSection water = section(3);
			water.setBlock(1, 2, 3, 86);
			ChunkSection stone = section(0);
			stone.setBlock(4, 5, 6, 1);
			respawnInTwoSections();

			ClientboundLevelChunkWithLight chunk = assertInstanceOf(ClientboundLevelChunkWithLight.class,
					packets.decode(chunk(water, stone)));

			assertEquals(new ChunkPosition(0, 0), chunk.position());
			assertEquals(86, chunk.sections().getFirst().blockState(1, 2, 3));
			assertEquals(LevelChunkSection.AIR, chunk.sections().getFirst().blockState(0, 0, 0));
			assertEquals(1, chunk.sections().get(1).blockState(4, 5, 6));
		}

		/**
		 * Respawns the connection in an overworld of two sections from height -64, which the table's chunk
		 * translation sizes the column by.
		 */
		private void respawnInTwoSections() {
			packets.decode(new ClientboundRegistryDataPacket(Key.key("minecraft:dimension_type"), List.of(
					new RegistryEntry(Key.key("minecraft:overworld"), NbtMap.builder()
							.putString("effects", "minecraft:overworld")
							.putInt("min_y", -64)
							.putInt("height", 32)
							.build())
			)));
			ClientboundRespawn respawn = assertInstanceOf(ClientboundRespawn.class, packets.decode(
					new ClientboundRespawnPacket(new PlayerSpawnInfo(0, Key.key("minecraft:overworld"), 0,
							GameMode.SURVIVAL, GameMode.SURVIVAL, false, false, null, 0, 63), false, false)));
			assertEquals(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"),
					me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), -64, 32),
					respawn.dimensionType());
		}

		private static ChunkSection section(int fluids) {
			return new ChunkSection(0, fluids, DataPalette.createForBlockState(LevelChunkSection.AIR, BLOCK_STATES),
					DataPalette.createForBiome(0, BIOMES));
		}

		private static ClientboundLevelChunkWithLightPacket chunk(ChunkSection... sections) {
			ByteBuf buf = Unpooled.buffer();
			for (ChunkSection section : sections) MinecraftTypes.writeChunkSection(buf, section);

			LightUpdateData light = new LightUpdateData(new BitSet(), new BitSet(), new BitSet(), new BitSet(), List.of(),
					List.of());
			return new ClientboundLevelChunkWithLightPacket(0, 0, ByteBufUtil.getBytes(buf), Map.of(),
					new BlockEntityInfo[0], light);
		}
	}

	/**
	 * The release's packet table decodes the attributes Minecraft 26.2 added by the keys the release's library gives
	 * them.
	 */
	@Nested
	class Attributes {
		@Test
		void decodesTheAttributesTheReleaseAddedByTheirKeys() {
			assertEquals(new ClientboundUpdateAttributes(new EntityId(7), List.of(
					new AttributeSnapshot(me.whereareiam.anvil.player.api.model.Key.minecraft("bounciness"), 0.5, List.of()),
					new AttributeSnapshot(me.whereareiam.anvil.player.api.model.Key.minecraft("friction_modifier"), 1, List.of())
			)), packets.decode(new ClientboundUpdateAttributesPacket(7, List.of(
					new Attribute(AttributeType.Builtin.BOUNCINESS, 0.5, List.of()),
					new Attribute(AttributeType.Builtin.FRICTION_MODIFIER, 1, List.of())
			))));
		}
	}

	/**
	 * The release's registry entries carry any tag as their data, and the release's packet table reads a dimension
	 * type's description only from a compound, which names the type's block heights.
	 */
	@Nested
	class Connection {
		@Test
		void readsTheEffectsOfACompoundDescriptionAndTakesVanillaEffectsWithoutOne() {
			packets.decode(new ClientboundRegistryDataPacket(Key.key("minecraft:dimension_type"), List.of(
					new RegistryEntry(Key.key("minecraft:the_end"), null),
					new RegistryEntry(Key.key("example:void"), NbtMap.builder()
							.putString("effects", "minecraft:the_nether")
							.putInt("min_y", 0)
							.putInt("height", 128)
							.build())
			)));

			assertEquals(DimensionType.known(me.whereareiam.anvil.player.api.model.Key.minecraft("the_end")).toBuilder()
					.defaultClock(me.whereareiam.anvil.player.api.model.Key.minecraft("the_end")).build(),
					respawnInto(0).dimensionType());
			assertEquals(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.of("example", "void"),
					me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"), 0, 128),
					respawnInto(1).dimensionType());
		}

		@Test
		void readsTheClockADescriptionNamesAndTheClockOfAVanillaTypeWithoutOne() {
			packets.decode(new ClientboundRegistryDataPacket(Key.key("minecraft:dimension_type"), List.of(
					new RegistryEntry(Key.key("minecraft:overworld"), null),
					new RegistryEntry(Key.key("minecraft:the_nether"), null),
					new RegistryEntry(Key.key("example:void"), NbtMap.builder()
							.putString("skybox", "end")
							.putString("default_clock", "example:slow")
							.putInt("min_y", 0)
							.putInt("height", 256)
							.build())
			)));

			assertEquals(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), respawnInto(0).dimensionType().defaultClock());
			assertNull(respawnInto(1).dimensionType().defaultClock());
			assertEquals(me.whereareiam.anvil.player.api.model.Key.of("example", "slow"), respawnInto(2).dimensionType().defaultClock());
		}

		@Test
		void readsFastLavaFromTheEnvironmentAttributeOfADescriptionAndOfTheVanillaNether() {
			packets.decode(new ClientboundRegistryDataPacket(Key.key("minecraft:dimension_type"), List.of(
					new RegistryEntry(Key.key("minecraft:the_nether"), null),
					new RegistryEntry(Key.key("example:hot"), NbtMap.builder()
							.putString("skybox", "none")
							.putInt("min_y", 0)
							.putInt("height", 256)
							.putCompound("attributes", NbtMap.builder()
									.putCompound("minecraft:gameplay/fast_lava", NbtMap.builder()
											.putString("modifier", "xnor")
											.putBoolean("argument", false)
											.build())
									.build())
							.build()),
					new RegistryEntry(Key.key("example:flagged"), NbtMap.builder()
							.putInt("min_y", 0)
							.putInt("height", 256)
							.putBoolean("ultrawarm", true)
							.build())
			)));

			assertTrue(respawnInto(0).dimensionType().fastLava());
			assertTrue(respawnInto(1).dimensionType().fastLava());
			assertFalse(respawnInto(2).dimensionType().fastLava());
		}

		private ClientboundRespawn respawnInto(int type) {
			return (ClientboundRespawn) packets.decode(new ClientboundRespawnPacket(new PlayerSpawnInfo(type,
					Key.key("minecraft:arena"), 0, GameMode.SURVIVAL, GameMode.SURVIVAL, false, false, null, 0, 63), false, false));
		}
	}

	/**
	 * A session that records the packets sent on it and supports nothing else.
	 */
	private static ClientSession recording(List<Packet> sent) {
		return (ClientSession) Proxy.newProxyInstance(ClientSession.class.getClassLoader(), new Class<?>[]{ClientSession.class},
				(proxy, method, arguments) -> {
					if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

					sent.add((Packet) arguments[0]);
					return null;
				});
	}
}
