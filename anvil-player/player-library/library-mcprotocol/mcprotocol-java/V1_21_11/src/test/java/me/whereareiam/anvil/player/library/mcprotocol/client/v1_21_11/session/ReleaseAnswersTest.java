package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session;

import me.whereareiam.anvil.player.library.mcprotocol.client.TestClientListener;
import net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Animation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerSpawnInfo;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundPingPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAnimatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundPlayerLoadedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSwingPacket;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ReleaseAnswersTest {
	private final List<String> events = new ArrayList<>();
	private final List<Packet> sent = new ArrayList<>();
	private final ClientSession session = session();
	private final ReleaseAnswers answers = new ReleaseAnswers(new TestClientListener<>(events));

	@Test
	void reportsATeleportBeforeAcceptingItAndAnnouncingThatThePlayerLoaded() {
		answers.answer(session, new ClientboundPlayerPositionPacket(7, 1, 64, -2, 0, 0, 0, 90, -15));

		assertEquals(List.of("teleported 90.0 -15.0", "sent ServerboundAcceptTeleportationPacket", "sent ServerboundPlayerLoadedPacket"),
				events);
		assertEquals(7, assertInstanceOf(ServerboundAcceptTeleportationPacket.class, sent.getFirst()).getId());
		assertEquals(ServerboundPlayerLoadedPacket.INSTANCE, sent.get(1));
	}

	@Test
	void leavesEveryOtherPacketAlone() {
		answers.answer(session, new ClientboundPingPacket(42));

		assertEquals(List.of(), events);
	}

	@Test
	void swingsBackTheArmTheServerSwingsOfThePlayersOwnEntity() {
		answers.answer(session, new ClientboundLoginPacket(42, false, new Key[0], 20, 10, 10, false, true, false,
				new PlayerSpawnInfo(0, Key.key("minecraft", "overworld"), 0, GameMode.SURVIVAL, GameMode.SURVIVAL, false, false,
						null, 0, 63),
				false));

		answers.answer(session, new ClientboundAnimatePacket(42, Animation.SWING_ARM));
		answers.answer(session, new ClientboundAnimatePacket(42, Animation.SWING_OFFHAND));
		answers.answer(session, new ClientboundAnimatePacket(7, Animation.SWING_ARM));
		answers.answer(session, new ClientboundAnimatePacket(42, Animation.CRITICAL_HIT));

		assertEquals(List.of(Hand.MAIN_HAND, Hand.OFF_HAND), sent.stream()
				.map(packet -> assertInstanceOf(ServerboundSwingPacket.class, packet).getHand())
				.toList());
	}

	private ClientSession session() {
		Class<?>[] types = {ClientSession.class};
		return (ClientSession) Proxy.newProxyInstance(ClientSession.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

			Packet packet = (Packet) arguments[0];
			sent.add(packet);
			events.add("sent " + packet.getClass().getSimpleName());
			return null;
		});
	}
}
