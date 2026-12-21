package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11;

import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeModifier;
import me.whereareiam.anvil.edition.java.protocol.model.entity.state.AttributeSnapshot;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventAdd;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventRemove;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateName;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateProgress;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateProperties;
import me.whereareiam.anvil.edition.java.protocol.model.overlay.BossEventUpdateStyle;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundDisguisedChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChatCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.packet.configuration.ClientboundRegistryData;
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
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundClearTitles;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetActionBarText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetSubtitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitlesAnimation;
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
import me.whereareiam.anvil.edition.java.protocol.type.entity.AttributeOperation;
import me.whereareiam.anvil.edition.java.protocol.type.overlay.BossEventColor;
import me.whereareiam.anvil.edition.java.protocol.type.overlay.BossEventOverlay;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.library.mcprotocol.client.TestClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.BossBarColor;
import org.geysermc.mcprotocollib.protocol.data.game.BossBarDivision;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundBossEventPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveMobEffectPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateAttributesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundUpdateMobEffectPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundClearTitlesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetActionBarTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetSubtitleTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetTitleTextPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.title.ClientboundSetTitlesAnimationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerAbilitiesPacket;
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
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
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
			ClientSession session = client.open(ClientLogin.builder()
					.profile(ClientProfile.builder().name("Alice").uniqueId(new UUID(0, 1)).build())
					.minecraftVersion("1.21.11")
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
		assertEquals("hello there", assertInstanceOf(ServerboundChatPacket.class, sent.getFirst()).getMessage());
	}

	@Test
	void refusesToSendAPacketTheReleaseDoesNotCarry() {
		List<Packet> sent = new ArrayList<>();
		McProtocolClientAdapter client = new McProtocolClientAdapter();
		ClientSession session = recording(sent);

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
		assertTrue(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(0)).isFlying());
		assertFalse(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(1)).isFlying());
	}

	@Test
	void supportsExactlyThePacketsOfTheReleaseTable() {
		McProtocolClientAdapter client = new McProtocolClientAdapter();

		assertTrue(client.supports(ClientboundAddEntity.class));
		assertTrue(client.supports(ClientboundEntityPositionSync.class));
		assertTrue(client.supports(ClientboundSetEntityData.class));
		assertTrue(client.supports(ClientboundPlayerPosition.class));
		assertTrue(client.supports(ClientboundSystemChat.class));
		assertTrue(client.supports(ServerboundChat.class));
		assertTrue(client.supports(ServerboundChatCommand.class));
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
		assertTrue(client.supports(ServerboundSwing.class));
		assertTrue(client.supports(ServerboundUseItem.class));
		assertTrue(client.supports(ServerboundUseItemOn.class));
		assertTrue(client.supports(ServerboundInteract.class));
		assertTrue(client.supports(ServerboundAttack.class));
		assertTrue(client.supports(ClientboundCommands.class));
		assertTrue(client.supports(ClientboundCookieRequest.class));
		assertTrue(client.supports(ClientboundStoreCookie.class));
		assertTrue(client.supports(ServerboundCookieResponse.class));
		assertTrue(client.supports(ClientboundCustomPayload.class));
		assertTrue(client.supports(ServerboundCustomPayload.class));
		assertTrue(client.supports(ClientboundSound.class));
		assertTrue(client.supports(ClientboundSoundEntity.class));
		assertTrue(client.supports(ClientboundSetTitleText.class));
		assertTrue(client.supports(ClientboundSetActionBarText.class));
		assertTrue(client.supports(ClientboundBossEvent.class));
		assertTrue(client.supports(ClientboundContainerSetSlot.class));
		assertTrue(client.supports(ServerboundContainerClick.class));
		assertTrue(client.supports(ClientboundSetPlayerInventory.class));
		assertTrue(client.supports(ClientboundDisguisedChat.class));
		assertTrue(client.supports(ClientboundStartConfiguration.class));
		assertTrue(client.supports(ClientboundShowDialog.class));
		assertTrue(client.supports(ClientboundRegistryData.class));
		assertTrue(client.supports(ServerboundCustomClickAction.class));
		assertTrue(client.supports(ClientboundSetTime.class));
		assertTrue(client.supports(ClientboundGameEvent.class));
		assertTrue(client.supports(ClientboundInitializeBorder.class));
		assertTrue(client.supports(ClientboundSetDefaultSpawnPosition.class));
		assertFalse(client.supports(UnknownPacket.class));
	}

	/**
	 * The release's packet table decodes the attributes of entities, which the release's library names as Minecraft
	 * 1.21.2 does, with each modifier by its key.
	 */
	@Nested
	class Attributes {
		@Test
		void decodesAttributesByTheirKeysAndModifiersByTheirKeys() {
			assertEquals(new ClientboundUpdateAttributes(new EntityId(42), List.of(
					new AttributeSnapshot(me.whereareiam.anvil.player.api.model.Key.minecraft("movement_speed"), 0.1, List.of(
							new AttributeModifier("minecraft:sprinting", 0.3, AttributeOperation.ADD_MULTIPLIED_TOTAL),
							new AttributeModifier("example:boots", 0.05, AttributeOperation.ADD_VALUE),
							new AttributeModifier("example:potion", 0.2, AttributeOperation.ADD_MULTIPLIED_BASE))),
					new AttributeSnapshot(me.whereareiam.anvil.player.api.model.Key.minecraft("block_interaction_range"), 4.5, List.of())
			)), packets.decode(new ClientboundUpdateAttributesPacket(42, List.of(
					new Attribute(AttributeType.Builtin.MOVEMENT_SPEED, 0.1, List.of(
							modifier(Key.key("minecraft", "sprinting"), 0.3, ModifierOperation.ADD_MULTIPLIED_TOTAL),
							modifier(Key.key("example", "boots"), 0.05, ModifierOperation.ADD),
							modifier(Key.key("example", "potion"), 0.2, ModifierOperation.ADD_MULTIPLIED_BASE))),
					new Attribute(AttributeType.Builtin.BLOCK_INTERACTION_RANGE, 4.5, List.of())
			))));
		}

		@Test
		void carriesTheAttributeUpdate() {
			assertTrue(packets.supports(ClientboundUpdateAttributes.class));
		}

		private static org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier modifier(
				Key id,
				double amount,
				ModifierOperation operation
		) {
			return new org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier(id, amount, operation);
		}
	}

	/**
	 * The release's packet table decodes the effects of entities by the keys of the library's effects, the effects this
	 * release added included.
	 */
	@Nested
	class Effects {
		@Test
		void decodesAnAddedEffectByItsKey() {
			assertEquals(ClientboundUpdateMobEffect.builder().entityId(new EntityId(42))
					.effect(me.whereareiam.anvil.player.api.model.Key.minecraft("jump_boost")).amplifier(1)
					.duration(600).build(),
					packets.decode(new ClientboundUpdateMobEffectPacket(42, Effect.JUMP_BOOST, 1, 600, true, false, true,
							false)));
		}

		@Test
		void decodesARemovedEffectByItsKey() {
			assertEquals(new ClientboundRemoveMobEffect(new EntityId(42), me.whereareiam.anvil.player.api.model.Key.minecraft("speed")),
					packets.decode(new ClientboundRemoveMobEffectPacket(42, Effect.SPEED)));
			assertEquals(new ClientboundRemoveMobEffect(new EntityId(42),
					me.whereareiam.anvil.player.api.model.Key.minecraft("breath_of_the_nautilus")),
					packets.decode(new ClientboundRemoveMobEffectPacket(42, Effect.BREATH_OF_THE_NAUTILUS)));
		}
	}

	/**
	 * The release's packet table decodes titles, action bars and boss bars through the overlay translation of the 1.20.5
	 * chain.
	 */
	@Nested
	class Overlays {
		private static final UUID BAR = new UUID(0, 1);

		@Test
		void decodesTitlesSubtitlesTimesClearsAndActionBarsAsPlainText() {
			assertEquals(new ClientboundSetTitlesAnimation(5, 40, 5),
					packets.decode(new ClientboundSetTitlesAnimationPacket(5, 40, 5)));
			assertEquals(new ClientboundSetSubtitleText("by Alice"),
					packets.decode(new ClientboundSetSubtitleTextPacket(Component.text("by ").append(Component.text("Alice")))));
			assertEquals(new ClientboundSetTitleText("example.announcement Alice"), packets.decode(
					new ClientboundSetTitleTextPacket(Component.translatable("example.announcement", Component.text("Alice")))));
			assertEquals(new ClientboundSetActionBarText("press key.jump"), packets.decode(
					new ClientboundSetActionBarTextPacket(Component.text("press ").append(Component.keybind("key.jump")))));
			assertEquals(new ClientboundClearTitles(true), packets.decode(new ClientboundClearTitlesPacket(true)));
		}

		@Test
		void decodesEachBossBarActionWithTheVanillaColorAndOverlay() {
			assertEquals(new ClientboundBossEvent(BAR, BossEventAdd.builder()
					.name("Event")
					.progress(1F)
					.color(BossEventColor.BLUE)
					.overlay(BossEventOverlay.PROGRESS)
					.playMusic(true)
					.build()), packets.decode(new ClientboundBossEventPacket(BAR, Component.text("Event"), 1F, BossBarColor.CYAN,
					BossBarDivision.NONE, false, true, false)));
			assertEquals(new ClientboundBossEvent(BAR, new BossEventUpdateProgress(0.5F)),
					packets.decode(new ClientboundBossEventPacket(BAR, 0.5F)));
			assertEquals(new ClientboundBossEvent(BAR, new BossEventUpdateName("Event ends soon")),
					packets.decode(new ClientboundBossEventPacket(BAR, Component.text("Event ends soon"))));
			BossEventUpdateStyle style = new BossEventUpdateStyle(BossEventColor.GREEN, BossEventOverlay.NOTCHED_12);
			assertEquals(new ClientboundBossEvent(BAR, style),
					packets.decode(new ClientboundBossEventPacket(BAR, BossBarColor.LIME, BossBarDivision.NOTCHES_12)));
			assertEquals(new ClientboundBossEvent(BAR, new BossEventUpdateProperties(true, false, true)),
					packets.decode(new ClientboundBossEventPacket(BAR, true, false, true)));
			assertEquals(new ClientboundBossEvent(BAR, new BossEventRemove()),
					packets.decode(new ClientboundBossEventPacket(BAR)));
		}

		@Test
		void mapsEveryColorAndOverlayOfTheRelease() {
			List<BossEventColor> colors = Arrays.stream(BossBarColor.values())
					.map(color -> assertInstanceOf(ClientboundBossEvent.class,
							packets.decode(new ClientboundBossEventPacket(BAR, color, BossBarDivision.NONE))).operation())
					.map(operation -> assertInstanceOf(BossEventUpdateStyle.class, operation).color())
					.toList();
			List<BossEventOverlay> overlays = Arrays.stream(BossBarDivision.values())
					.map(division -> assertInstanceOf(ClientboundBossEvent.class,
							packets.decode(new ClientboundBossEventPacket(BAR, BossBarColor.PINK, division))).operation())
					.map(operation -> assertInstanceOf(BossEventUpdateStyle.class, operation).overlay())
					.toList();

			assertEquals(List.of(BossEventColor.values()), colors);
			assertEquals(List.of(BossEventOverlay.values()), overlays);
		}

		@Test
		void decodesNoKeepAliveAndRefusesToSendAPacketOfNoArea() {
			assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
			assertThrows(ProtocolUnavailableException.class, () -> packets.encode(new UnknownPacket()));
		}

		@Test
		void carriesEveryScreenPacket() {
			for (Class<? extends JavaPacket> screen : List.of(
					ClientboundSetTitleText.class,
					ClientboundSetSubtitleText.class,
					ClientboundSetTitlesAnimation.class,
					ClientboundClearTitles.class,
					ClientboundSetActionBarText.class,
					ClientboundBossEvent.class
			)) assertTrue(packets.supports(screen), screen.getName());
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
	private static ClientSession recording(List<Packet> sent) {
		Class<?>[] types = {ClientSession.class};
		return (ClientSession) Proxy.newProxyInstance(ClientSession.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

			sent.add((Packet) arguments[0]);
			return null;
		});
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
