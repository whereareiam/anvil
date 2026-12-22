package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.configuration;

import me.whereareiam.anvil.api.player.type.ClientLoader;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientBrand;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.HandPreference;
import org.geysermc.mcprotocollib.protocol.data.game.setting.ChatVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.setting.SkinPart;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundClientInformationPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundCustomPayloadPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundFinishConfigurationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundConfigurationAcknowledgedPacket;
import org.geysermc.mcprotocollib.protocol.packet.login.clientbound.ClientboundGameProfilePacket;
import org.geysermc.mcprotocollib.protocol.packet.login.serverbound.ServerboundLoginAcknowledgedPacket;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientConfigurationTest {
	private final List<Packet> sent = new ArrayList<>();
	private final Session session = session();
	private final ClientConfiguration configuration = new ClientConfiguration(
			ClientSettings.builder().locale("de_de").viewDistance(6).build(), ClientLoader.VANILLA);

	@Test
	void sendsTheBrandAndThenTheClientInformationWhenTheConfigurationStarts() {
		configuration.packetReceived(session, new ClientboundGameProfilePacket(new GameProfile(new UUID(0, 1), "Alice"), false));

		assertEquals(List.of(ServerboundCustomPayloadPacket.class, ServerboundClientInformationPacket.class),
				sent.stream().map(Packet::getClass).toList());
		ServerboundCustomPayloadPacket brand = (ServerboundCustomPayloadPacket) sent.getFirst();
		assertEquals(ClientBrand.CHANNEL, brand.getChannel().asString());
		assertArrayEquals(ClientBrand.payload(), brand.getData());

		ServerboundClientInformationPacket information = (ServerboundClientInformationPacket) sent.get(1);
		assertEquals("de_de", information.getLocale());
		assertEquals(6, information.getRenderDistance());
		assertEquals(ChatVisibility.FULL, information.getChatVisibility());
		assertTrue(information.isUseChatColors());
		assertEquals(Arrays.asList(SkinPart.values()), information.getVisibleParts());
		assertEquals(HandPreference.RIGHT_HAND, information.getMainHand());
		assertFalse(information.isTextFilteringEnabled());
		assertTrue(information.isAllowsListing());
	}

	@Test
	void sendsNothingWhenTheServerStartsAnotherConfiguration() {
		configuration.packetSent(session, new ServerboundConfigurationAcknowledgedPacket());
		configuration.packetReceived(session, new ClientboundFinishConfigurationPacket());

		assertEquals(List.of(), sent);
	}

	/**
	 * MCProtocolLib 1.21 reports the acknowledgement written before it switches the session to the configuration, so
	 * a payload sent then would leave in the login phase.
	 */
	@Test
	void waitsForTheLibraryToSwitchToTheConfigurationAfterAcknowledgingTheLogin() {
		configuration.packetSent(session, new ServerboundLoginAcknowledgedPacket());

		assertEquals(List.of(), sent);
	}

	private Session session() {
		Class<?>[] types = {Session.class};
		return (Session) Proxy.newProxyInstance(Session.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

			sent.add((Packet) arguments[0]);
			return null;
		});
	}
}
