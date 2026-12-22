package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4;

import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import com.github.steveice10.mc.protocol.data.game.entity.player.PlayerState;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.ClientboundRemoveMobEffectPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.ClientboundUpdateMobEffectPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.player.ServerboundPlayerAbilitiesPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.player.ServerboundPlayerCommandPacket;
import com.github.steveice10.opennbt.tag.builtin.CompoundTag;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.event.session.DisconnectedEvent;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundDisguisedChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChatCommand;
import me.whereareiam.anvil.edition.java.protocol.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.cookie.ClientboundCookieRequest;
import me.whereareiam.anvil.edition.java.protocol.cookie.ClientboundStoreCookie;
import me.whereareiam.anvil.edition.java.protocol.cookie.ServerboundCookieResponse;
import me.whereareiam.anvil.edition.java.protocol.dialog.ClientboundShowDialog;
import me.whereareiam.anvil.edition.java.protocol.dialog.ServerboundCustomClickAction;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundAddEntity;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundEntityPositionSync;
import me.whereareiam.anvil.edition.java.protocol.entity.move.ClientboundSetEntityMotion;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundUpdateAttributes;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundAttack;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundInteract;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundSwing;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundUseItem;
import me.whereareiam.anvil.edition.java.protocol.interaction.ServerboundUseItemOn;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ClientboundContainerSetSlot;
import me.whereareiam.anvil.edition.java.protocol.inventory.container.ServerboundContainerClick;
import me.whereareiam.anvil.edition.java.protocol.inventory.player.ClientboundSetPlayerInventory;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundBossEvent;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetActionBarText;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.payload.ServerboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.player.ClientboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.player.ClientboundPlayerPosition;
import me.whereareiam.anvil.edition.java.protocol.player.ServerboundClientTickEnd;
import me.whereareiam.anvil.edition.java.protocol.player.ServerboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.player.ServerboundPlayerCommand;
import me.whereareiam.anvil.edition.java.protocol.player.ServerboundPlayerInput;
import me.whereareiam.anvil.edition.java.protocol.player.move.ServerboundMovePlayerPos;
import me.whereareiam.anvil.edition.java.protocol.player.move.ServerboundMovePlayerPosRot;
import me.whereareiam.anvil.edition.java.protocol.player.move.ServerboundMovePlayerRot;
import me.whereareiam.anvil.edition.java.protocol.player.move.ServerboundMovePlayerStatusOnly;
import me.whereareiam.anvil.edition.java.protocol.player.type.PlayerCommandAction;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSound;
import me.whereareiam.anvil.edition.java.protocol.sound.ClientboundSoundEntity;
import me.whereareiam.anvil.edition.java.protocol.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.world.ClientboundSetDefaultSpawnPosition;
import me.whereareiam.anvil.edition.java.protocol.world.ClientboundSetTime;
import me.whereareiam.anvil.edition.java.protocol.world.border.ClientboundInitializeBorder;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.TestClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import net.kyori.adventure.text.Component;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class McProtocolClientAdapterTest {
	private static final int TIMEOUT_MILLIS = 10_000;

	@Test
	void connectsFromTheSourceAddressAndAnnouncesTheVirtualHost() throws Exception {
		InetAddress source = InetAddress.getByAddress(new byte[]{127, 0, 0, 2});
		assumeTrue(bindable(source), "127.0.0.2 is not configured on this machine");

		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			server.setSoTimeout(TIMEOUT_MILLIS);
			McProtocolClientAdapter client = new McProtocolClientAdapter();
			Session session = client.open(ClientLogin.builder()
					.profile(ClientProfile.builder().name("Alice").uniqueId(new UUID(0, 1)).build())
					.minecraftVersion("1.19.4")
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
	void sendsSneakingThroughThePlayerStateOfTheRelease() {
		List<Packet> sent = new ArrayList<>();

		new McProtocolClientAdapter().send(recording(sent),
				new ServerboundPlayerCommand(new EntityId(7), PlayerCommandAction.PRESS_SHIFT_KEY));

		ServerboundPlayerCommandPacket command = assertInstanceOf(ServerboundPlayerCommandPacket.class, sent.getFirst());
		assertEquals(7, command.getEntityId());
		assertEquals(PlayerState.START_SNEAKING, command.getState());
	}

	@Test
	void decodesTheEffectsOfTheReleaseWithTheirFactorDataByTheirRegistryKeys() {
		PacketTable<Packet> packets = McProtocolClientAdapter.packets(PacketDemand.EVERY);

		assertEquals(ClientboundUpdateMobEffect.builder().entityId(new EntityId(7)).effect(Key.minecraft("darkness")).amplifier(0)
						.duration(260).build(),
				packets.decode(new ClientboundUpdateMobEffectPacket(7, Effect.DARKNESS, 0, 260, false, true,
						new CompoundTag("factor_calculation_data"))));
		assertEquals(new ClientboundRemoveMobEffect(new EntityId(7), Key.minecraft("darkness")),
				packets.decode(new ClientboundRemoveMobEffectPacket(7, Effect.DARKNESS)));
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
		assertTrue(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(0)).isFlying());
		assertFalse(assertInstanceOf(ServerboundPlayerAbilitiesPacket.class, sent.get(1)).isFlying());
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
		assertTrue(client.supports(ClientboundDisguisedChat.class));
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
		assertFalse(client.supports(UnknownPacket.class));
	}

	@Test
	void flattensTheComponentReasonOfAClosedConnection() {
		Session session = recording(new ArrayList<>());

		Component reason = Component.translatable("multiplayer.disconnect.kicked", Component.text("Alice"));

		assertEquals("multiplayer.disconnect.kicked Alice",
				McProtocolClientAdapter.reason(new DisconnectedEvent(session, reason, null)));
		assertEquals("", McProtocolClientAdapter.reason(new DisconnectedEvent(session, null, null)));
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
