package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1;

import com.github.steveice10.mc.protocol.data.game.chunk.Chunk;
import com.github.steveice10.mc.protocol.data.game.chunk.Column;
import com.github.steveice10.mc.protocol.data.game.entity.attribute.Attribute;
import com.github.steveice10.mc.protocol.data.game.entity.attribute.AttributeType;
import com.github.steveice10.mc.protocol.data.game.entity.attribute.ModifierOperation;
import com.github.steveice10.mc.protocol.data.game.entity.player.GameMode;
import com.github.steveice10.mc.protocol.data.game.entity.player.PlayerState;
import com.github.steveice10.mc.protocol.data.game.entity.player.PositionElement;
import com.github.steveice10.mc.protocol.packet.ingame.client.ClientChatPacket;
import com.github.steveice10.mc.protocol.packet.ingame.client.player.ClientPlayerAbilitiesPacket;
import com.github.steveice10.mc.protocol.packet.ingame.client.player.ClientPlayerMovementPacket;
import com.github.steveice10.mc.protocol.packet.ingame.client.player.ClientPlayerPositionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.client.player.ClientPlayerRotationPacket;
import com.github.steveice10.mc.protocol.packet.ingame.client.player.ClientPlayerStatePacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerJoinGamePacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerRespawnPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.ServerEntityPropertiesPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.player.ServerPlayerAbilitiesPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.entity.player.ServerPlayerPositionRotationPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.world.ServerChunkDataPacket;
import com.github.steveice10.opennbt.tag.builtin.ByteTag;
import com.github.steveice10.opennbt.tag.builtin.CompoundTag;
import com.github.steveice10.opennbt.tag.builtin.IntTag;
import com.github.steveice10.opennbt.tag.builtin.ListTag;
import com.github.steveice10.opennbt.tag.builtin.StringTag;
import com.github.steveice10.opennbt.tag.builtin.Tag;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeModifier;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeSnapshot;
import me.whereareiam.anvil.edition.java.protocol.model.world.Vec3d;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.ChunkPosition;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.LevelChunkSection;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundDisguisedChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChatCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ClientboundCookieRequest;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ClientboundStoreCookie;
import me.whereareiam.anvil.edition.java.protocol.packet.cookie.ServerboundCookieResponse;
import me.whereareiam.anvil.edition.java.protocol.packet.dialog.ClientboundShowDialog;
import me.whereareiam.anvil.edition.java.protocol.packet.dialog.ServerboundCustomClickAction;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundEntityPositionSync;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.move.ClientboundSetEntityMotion;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateAttributes;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundAttack;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundInteract;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundSwing;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundUseItem;
import me.whereareiam.anvil.edition.java.protocol.packet.interaction.ServerboundUseItemOn;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.packet.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundBossEvent;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetActionBarText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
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
import me.whereareiam.anvil.edition.java.protocol.packet.sound.ClientboundSound;
import me.whereareiam.anvil.edition.java.protocol.packet.sound.ClientboundSoundEntity;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundSetDefaultSpawnPosition;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundSetTime;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundInitializeBorder;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.type.entity.AttributeOperation;
import me.whereareiam.anvil.edition.java.protocol.type.entity.Relative;
import me.whereareiam.anvil.edition.java.protocol.type.player.PlayerCommandAction;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.TestClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class McProtocolClientAdapterTest {
	private static final int TIMEOUT_MILLIS = 10_000;

	private final PacketTable<Packet> packets = McProtocolClientAdapter.packets(PacketDemand.EVERY);

	@Test
	void connectsFromTheSourceAddressAndAnnouncesTheVirtualHost() throws Exception {
		InetAddress source = InetAddress.getByAddress(new byte[]{127, 0, 0, 2});
		assumeTrue(bindable(source), "127.0.0.2 is not configured on this machine");

		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			server.setSoTimeout(TIMEOUT_MILLIS);
			McProtocolClientAdapter client = new McProtocolClientAdapter();
			Session session = client.open(ClientLogin.builder()
					.profile(ClientProfile.builder().name("Alice").uniqueId(new UUID(0, 1)).build())
					.minecraftVersion("1.17.1")
					.settings(ClientSettings.builder().locale("en_us").viewDistance(8).build())
					.connection(ClientConnection.builder()
							.host(server.getInetAddress().getHostAddress())
							.port(server.getLocalPort())
							.virtualHost("lobby.example.test")
							.sourceAddress(source.getHostAddress())
							.build())
					.build(), new TestClientListener<>());
			client.connect(session);

			try (Socket connection = server.accept()) {
				connection.setSoTimeout(TIMEOUT_MILLIS);
				assertEquals(source, connection.getInetAddress());

				DataInputStream handshake = new DataInputStream(connection.getInputStream());
				varInt(handshake);
				assertEquals(0, varInt(handshake));
				assertEquals(client.protocolNumber(), varInt(handshake));
				byte[] host = new byte[varInt(handshake)];
				handshake.readFully(host);
				assertEquals("lobby.example.test", new String(host, StandardCharsets.UTF_8));
				assertEquals(server.getLocalPort(), handshake.readUnsignedShort());
			} finally {
				client.disconnect(session, "Finished");
			}
		}
	}

	@Test
	void sendsAPacketEncodedThroughTheReleaseTable() {
		List<Packet> sent = new ArrayList<>();

		new McProtocolClientAdapter().send(recording(sent), new ServerboundChat("hello there"));

		assertEquals(1, sent.size());
		assertEquals("hello there", assertInstanceOf(ClientChatPacket.class, sent.getFirst()).getMessage());
	}

	@Test
	void refusesToSendAPacketTheReleaseDoesNotCarry() {
		List<Packet> sent = new ArrayList<>();
		McProtocolClientAdapter client = new McProtocolClientAdapter();
		Session session = recording(sent);

		assertThrows(ProtocolUnavailableException.class, () -> client.send(session, new UnknownPacket()));
		assertEquals(List.of(), sent);
	}

	@Test
	void sendsTheFlightThePlayerStartsOrStopsAsTheFlyingFlagOfTheAbilities() {
		List<Packet> sent = new ArrayList<>();
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		client.send(recording(sent), new ServerboundPlayerAbilities(true));
		client.send(recording(sent), new ServerboundPlayerAbilities(false));

		assertEquals(2, sent.size());
		assertTrue(assertInstanceOf(ClientPlayerAbilitiesPacket.class, sent.get(0)).isFlying());
		assertFalse(assertInstanceOf(ClientPlayerAbilitiesPacket.class, sent.get(1)).isFlying());
	}

	@Test
	void supportsExactlyThePacketsOfTheReleaseTable() {
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		assertTrue(client.supports(ClientboundAddEntity.class));
		assertTrue(client.supports(ClientboundSetEntityData.class));
		assertTrue(client.supports(ClientboundPlayerPosition.class));
		assertFalse(client.supports(ClientboundEntityPositionSync.class));
		assertTrue(client.supports(ClientboundSystemChat.class));
		assertTrue(client.supports(ServerboundChat.class));
		assertTrue(client.supports(ServerboundChatCommand.class));
		assertTrue(client.supports(ServerboundMovePlayerPosRot.class));
		assertTrue(client.supports(ServerboundMovePlayerPos.class));
		assertTrue(client.supports(ServerboundMovePlayerRot.class));
		assertTrue(client.supports(ServerboundMovePlayerStatusOnly.class));
		assertTrue(client.supports(ServerboundPlayerAbilities.class));
		assertTrue(client.supports(ServerboundPlayerCommand.class));
		assertFalse(client.supports(ServerboundPlayerInput.class));
		assertFalse(client.supports(ServerboundClientTickEnd.class));
		assertTrue(client.supports(ClientboundPlayerAbilities.class));
		assertTrue(client.supports(ClientboundSetEntityMotion.class));
		assertTrue(client.supports(ClientboundUpdateAttributes.class));
		assertTrue(client.supports(ClientboundUpdateMobEffect.class));
		assertTrue(client.supports(ClientboundRemoveMobEffect.class));
		assertTrue(client.supports(ServerboundSwing.class));
		assertTrue(client.supports(ServerboundUseItem.class));
		assertTrue(client.supports(ServerboundUseItemOn.class));
		assertTrue(client.supports(ServerboundInteract.class));
		assertTrue(client.supports(ServerboundAttack.class));
		assertTrue(client.supports(ClientboundCommands.class));
		assertTrue(client.supports(ClientboundSound.class));
		assertTrue(client.supports(ClientboundSoundEntity.class));
		assertTrue(client.supports(ClientboundSetTitleText.class));
		assertTrue(client.supports(ClientboundSetActionBarText.class));
		assertTrue(client.supports(ClientboundBossEvent.class));
		assertTrue(client.supports(ClientboundContainerSetSlot.class));
		assertTrue(client.supports(ServerboundContainerClick.class));
		assertTrue(client.supports(ClientboundLogin.class));
		assertFalse(client.supports(ClientboundDisguisedChat.class));
		assertFalse(client.supports(ClientboundCookieRequest.class));
		assertFalse(client.supports(ClientboundStoreCookie.class));
		assertFalse(client.supports(ServerboundCookieResponse.class));
		assertTrue(client.supports(ClientboundCustomPayload.class));
		assertTrue(client.supports(ServerboundCustomPayload.class));
		assertTrue(client.supports(ClientboundSetPlayerInventory.class));
		assertFalse(client.supports(ClientboundStartConfiguration.class));
		assertFalse(client.supports(ClientboundShowDialog.class));
		assertFalse(client.supports(ServerboundCustomClickAction.class));
		assertTrue(client.supports(ClientboundSetTime.class));
		assertTrue(client.supports(ClientboundGameEvent.class));
		assertTrue(client.supports(ClientboundInitializeBorder.class));
		assertTrue(client.supports(ClientboundSetDefaultSpawnPosition.class));
		assertFalse(client.supports(UnknownPacket.class));
	}

	/**
	 * The release's packet table decodes attributes through the attribute translation of the 1.16 chain, whose library
	 * on this release keeps the attribute keys of Minecraft 1.16 with their categories.
	 */
	@Nested
	class Attributes {
		private static final UUID SPRINTING = UUID.fromString("662a6b8d-da3e-4c1c-8813-96ea6097278d");

		@Test
		void decodesTheAttributesInTheNamesOfMinecraft1212WithTheirModifiers() {
			assertEquals(new ClientboundUpdateAttributes(new EntityId(7), List.of(
					new AttributeSnapshot(Key.minecraft("movement_speed"), 0.1, List.of(
							new AttributeModifier(SPRINTING.toString(), 0.3, AttributeOperation.ADD_MULTIPLIED_TOTAL))),
					new AttributeSnapshot(Key.minecraft("jump_strength"), 0.7, List.of()),
					new AttributeSnapshot(Key.minecraft("spawn_reinforcements"), 0.05, List.of()),
					new AttributeSnapshot(Key.of("forge", "entity_gravity"), 0.08, List.of())
			)), packets.decode(new ServerEntityPropertiesPacket(7, List.of(
					new Attribute(AttributeType.GENERIC_MOVEMENT_SPEED, 0.1, List.of(
							new com.github.steveice10.mc.protocol.data.game.entity.attribute.AttributeModifier(SPRINTING,
									0.3, ModifierOperation.MULTIPLY))),
					new Attribute(AttributeType.HORSE_JUMP_STRENGTH, 0.7),
					new Attribute(AttributeType.ZOMBIE_SPAWN_REINFORCEMENTS, 0.05),
					new Attribute(AttributeType.ENTITY_GRAVITY, 0.08)
			))));
		}
	}

	/**
	 * The release's packet table decodes chunk columns through the chunk translation of the 1.16 chain, whose library on
	 * this release sizes a column's sections by the bits of the column's section mask, a multiple of 64, and whose
	 * levels may start below height 0.
	 */
	@Nested
	class Chunks {
		/**
		 * The sections the library reads for a level of 24 sections: as many as the mask's {@code BitSet} has bits.
		 */
		private static final int MASK_BITS = 64;

		@Test
		void keepsTheSectionsOfALevelBelowHeightZeroInTheirOrder() {
			Chunk[] chunks = new Chunk[MASK_BITS];
			chunks[0] = airFirst();
			chunks[0].set(1, 2, 3, 9);
			chunks[23] = airFirst();
			chunks[23].set(15, 15, 15, 7);

			ClientboundLevelChunkWithLight chunk = assertInstanceOf(ClientboundLevelChunkWithLight.class, packets.decode(
					new ServerChunkDataPacket(new Column(-2, 5, chunks, new CompoundTag[0], new CompoundTag(""),
							new int[1536]))));

			assertEquals(new ChunkPosition(-2, 5), chunk.position());
			assertEquals(MASK_BITS, chunk.sections().size());
			assertEquals(9, chunk.sections().getFirst().blockState(1, 2, 3));
			assertEquals(LevelChunkSection.EMPTY, chunk.sections().get(1));
			assertEquals(7, chunk.sections().get(23).blockState(15, 15, 15));
			assertEquals(LevelChunkSection.EMPTY, chunk.sections().get(24));
		}

		private static Chunk airFirst() {
			Chunk chunk = new Chunk();
			chunk.set(0, 0, 0, LevelChunkSection.AIR);
			return chunk;
		}
	}

	/**
	 * The release's packet table decodes the login and the respawn through the connection translation of the 1.16
	 * chain, which reads their game mode into the library's game mode as 1.16.5 does, and fast lava from a type's
	 * {@code ultrawarm}.
	 */
	@Nested
	class Connection {
		@Test
		void carriesTheGameModeOfTheLogin() {
			assertEquals(me.whereareiam.anvil.edition.java.protocol.type.player.GameMode.CREATIVE,
					((ClientboundLogin) packets.decode(login(GameMode.CREATIVE))).gameMode());
			assertEquals(me.whereareiam.anvil.edition.java.protocol.type.player.GameMode.SURVIVAL,
					((ClientboundLogin) packets.decode(login(GameMode.UNKNOWN))).gameMode());
		}

		@Test
		void carriesTheGameModeOfTheRespawn() {
			packets.decode(login(GameMode.SURVIVAL));

			assertEquals(me.whereareiam.anvil.edition.java.protocol.type.player.GameMode.SPECTATOR,
					((ClientboundRespawn) packets.decode(new ServerRespawnPacket(overworld(), "minecraft:overworld", 0,
							GameMode.SPECTATOR, GameMode.SURVIVAL, false, false, true))).gameMode());
			assertEquals(me.whereareiam.anvil.edition.java.protocol.type.player.GameMode.ADVENTURE,
					((ClientboundRespawn) packets.decode(new ServerRespawnPacket(overworld(), "minecraft:overworld", 0,
							GameMode.ADVENTURE, GameMode.SPECTATOR, false, false, true))).gameMode());
		}

		@Test
		void readsFastLavaFromTheUltrawarmFlagOfTheType() {
			packets.decode(login(GameMode.SURVIVAL));

			assertFalse(((ClientboundLogin) packets.decode(login(GameMode.SURVIVAL))).dimensionType().fastLava());
			assertTrue(((ClientboundRespawn) packets.decode(new ServerRespawnPacket(nether(), "minecraft:the_nether", 0,
					GameMode.SURVIVAL, GameMode.SURVIVAL, false, false, true))).dimensionType().fastLava());
		}

		private static ServerJoinGamePacket login(GameMode mode) {
			return new ServerJoinGamePacket(42, false, mode, GameMode.UNKNOWN, 1,
					new String[]{"minecraft:overworld", "minecraft:the_nether"}, codec(), overworld(),
					"minecraft:overworld", 0, 20, 10, false, true, false, false);
		}

		private static CompoundTag overworld() {
			return type("minecraft:overworld", -64, 384, false);
		}

		private static CompoundTag nether() {
			return type("minecraft:the_nether", 0, 256, true);
		}

		private static CompoundTag type(String effects, int minY, int height, boolean ultrawarm) {
			CompoundTag type = new CompoundTag("");
			type.put(new StringTag("effects", effects));
			type.put(new IntTag("min_y", minY));
			type.put(new IntTag("height", height));
			type.put(new ByteTag("ultrawarm", (byte) (ultrawarm ? 1 : 0)));
			return type;
		}

		private static CompoundTag codec() {
			CompoundTag registry = new CompoundTag("minecraft:dimension_type");
			registry.put(new StringTag("type", "minecraft:dimension_type"));
			registry.put(new ListTag("value", List.<Tag>of(entry("minecraft:overworld", 0, overworld()),
					entry("minecraft:the_nether", 1, nether()))));
			CompoundTag codec = new CompoundTag("");
			codec.put(registry);
			return codec;
		}

		private static CompoundTag entry(String name, int id, CompoundTag type) {
			CompoundTag entry = new CompoundTag("");
			entry.put(new StringTag("name", name));
			entry.put(new IntTag("id", id));
			entry.put(new CompoundTag("element", type.getValue()));
			return entry;
		}
	}

	/**
	 * The release's packet table translates the player's packets through the player translation of the 1.16 chain,
	 * whose placement of the player also tells whether it leaves its vehicle and whose player command still carries
	 * sneaking.
	 */
	@Nested
	class Player {
		@Test
		void decodesThePlacementKeepingTheVelocityAlongEachRelativeCoordinate() {
			assertEquals(ClientboundPlayerPosition.builder().position(new Vec3d(0.5, -32, 0.5)).yaw(0).pitch(10)
							.relatives(Set.of(Relative.Y, Relative.DELTA_Y, Relative.PITCH)).build(),
					packets.decode(new ServerPlayerPositionRotationPacket(0.5, -32, 0.5, 0, 10, 3, true,
							List.of(PositionElement.Y, PositionElement.PITCH))));
		}

		@Test
		void encodesTheMovementWithoutTheHorizontalCollision() {
			ClientPlayerPositionPacket position = assertInstanceOf(ClientPlayerPositionPacket.class,
					packets.encode(ServerboundMovePlayerPos.builder().position(new Vec3d(1, -40, 3)).onGround(true)
							.horizontalCollision(true).build()));
			ClientPlayerRotationPacket rotation = assertInstanceOf(ClientPlayerRotationPacket.class,
					packets.encode(ServerboundMovePlayerRot.builder().yaw(45).pitch(10).onGround(true).build()));

			assertEquals(List.of(1.0, -40.0, 3.0), List.of(position.getX(), position.getY(), position.getZ()));
			assertTrue(position.isOnGround());
			assertEquals(List.of(45f, 10f), List.of(rotation.getYaw(), rotation.getPitch()));
			assertTrue(assertInstanceOf(ClientPlayerMovementPacket.class,
					packets.encode(ServerboundMovePlayerStatusOnly.builder().onGround(true).build())).isOnGround());
		}

		@Test
		void encodesSneakingAndSprintingAsPlayerStates() {
			assertEquals(PlayerState.START_SNEAKING, state(PlayerCommandAction.PRESS_SHIFT_KEY));
			assertEquals(PlayerState.STOP_SNEAKING, state(PlayerCommandAction.RELEASE_SHIFT_KEY));
			assertEquals(PlayerState.START_SPRINTING, state(PlayerCommandAction.START_SPRINTING));
			assertEquals(PlayerState.STOP_SPRINTING, state(PlayerCommandAction.STOP_SPRINTING));
		}

		@Test
		void decodesTheAbilitiesOfThePlayer() {
			assertEquals(ClientboundPlayerAbilities.builder().invulnerable(true).flying(false).mayFly(true)
							.instabuild(true).flyingSpeed(0.05f).walkingSpeed(0.1f).build(),
					packets.decode(new ServerPlayerAbilitiesPacket(true, true, false, true, 0.05f, 0.1f)));
		}

		@Test
		void encodesTheFlightThePlayerStartsOrStopsAsTheOnlyAbilityItTells() {
			ClientPlayerAbilitiesPacket flying = assertInstanceOf(ClientPlayerAbilitiesPacket.class,
					packets.encode(new ServerboundPlayerAbilities(true)));
			ClientPlayerAbilitiesPacket landed = assertInstanceOf(ClientPlayerAbilitiesPacket.class,
					packets.encode(new ServerboundPlayerAbilities(false)));

			assertTrue(flying.isFlying());
			assertFalse(landed.isFlying());
		}

		private PlayerState state(PlayerCommandAction action) {
			ClientPlayerStatePacket state = assertInstanceOf(ClientPlayerStatePacket.class,
					packets.encode(new ServerboundPlayerCommand(new EntityId(7), action)));
			assertEquals(7, state.getEntityId());
			return state.getState();
		}
	}

	private static boolean bindable(InetAddress address) {
		try (Socket socket = new Socket()) {
			socket.bind(new InetSocketAddress(address, 0));
			return true;
		} catch (IOException unavailable) {
			return false;
		}
	}

	private static int varInt(DataInputStream input) throws IOException {
		int value = 0;
		for (int position = 0; position < 35; position += 7) {
			byte next = input.readByte();
			value |= (next & 0x7F) << position;
			if ((next & 0x80) == 0) return value;
		}

		throw new IOException("VarInt is too long");
	}

	/**
	 * A session that records the packets sent on it and supports nothing else.
	 */
	private static Session recording(List<Packet> sent) {
		Class<?>[] types = {Session.class};
		return (Session) Proxy.newProxyInstance(Session.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

			sent.add((Packet) arguments[0]);
			return null;
		});
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
