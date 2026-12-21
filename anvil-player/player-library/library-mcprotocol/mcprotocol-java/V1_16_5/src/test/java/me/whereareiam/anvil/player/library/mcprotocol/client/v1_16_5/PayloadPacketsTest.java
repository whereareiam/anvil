package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5;

import com.github.steveice10.mc.protocol.packet.ingame.client.ClientPluginMessagePacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerKeepAlivePacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerPluginMessagePacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class PayloadPacketsTest {
	private static final byte[] PAYLOAD = {1, 2, 3};

	private final PayloadPackets packets = new PayloadPackets();

	@Test
	void decodesAPluginMessageWithItsChannelAsAKey() {
		ClientboundCustomPayload payload = assertInstanceOf(ClientboundCustomPayload.class,
				packets.decode(new ServerPluginMessagePacket("example:sync", PAYLOAD)));

		assertEquals(Key.of("example", "sync"), payload.channel());
		assertArrayEquals(PAYLOAD, payload.payload());
	}

	@Test
	void encodesAPayloadAsAPluginMessage() {
		ClientPluginMessagePacket message = assertInstanceOf(ClientPluginMessagePacket.class,
				packets.encode(new ServerboundCustomPayload(Key.of("example", "action"), PAYLOAD)));

		assertEquals("example:action", message.getChannel());
		assertArrayEquals(PAYLOAD, message.getData());
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ServerKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesBothDirectionsOfCustomPayloads() {
		assertEquals(Set.of(ClientboundCustomPayload.class, ServerboundCustomPayload.class), packets.packets());
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
