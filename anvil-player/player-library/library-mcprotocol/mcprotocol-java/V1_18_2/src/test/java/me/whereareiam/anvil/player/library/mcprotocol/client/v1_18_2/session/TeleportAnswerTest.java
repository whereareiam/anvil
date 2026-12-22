package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.session;

import com.github.steveice10.mc.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import com.github.steveice10.packetlib.Session;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.player.library.mcprotocol.client.TestClientListener;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class TeleportAnswerTest {
	private final List<String> events = new ArrayList<>();
	private final List<Packet> sent = new ArrayList<>();
	private final Session session = session();
	private final TeleportAnswer answers = new TeleportAnswer(new TestClientListener<>(events));

	@Test
	void reportsATeleportBeforeAcceptingIt() {
		answers.answer(session, new ClientboundPlayerPositionPacket(1, 64, -2, 90, -15, 7, false));

		assertEquals(List.of("teleported 90.0 -15.0", "sent ServerboundAcceptTeleportationPacket"), events);
		assertEquals(7, assertInstanceOf(ServerboundAcceptTeleportationPacket.class, sent.getFirst()).getId());
	}

	@Test
	void leavesEveryOtherPacketAlone() {
		answers.answer(session, new ServerboundAcceptTeleportationPacket(3));

		assertEquals(List.of(), events);
	}

	private Session session() {
		Class<?>[] types = {Session.class};
		return (Session) Proxy.newProxyInstance(Session.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("send")) throw new UnsupportedOperationException(method.getName());

			Packet packet = (Packet) arguments[0];
			sent.add(packet);
			events.add("sent " + packet.getClass().getSimpleName());
			return null;
		});
	}
}
