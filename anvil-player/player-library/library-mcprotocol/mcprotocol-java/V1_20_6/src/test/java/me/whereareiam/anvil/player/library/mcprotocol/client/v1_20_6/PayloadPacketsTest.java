package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6;

import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
import net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundCustomPayloadPacket;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.common.serverbound.ServerboundCustomPayloadPacket;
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
	void decodesAPayloadWithItsChannel() {
		ClientboundCustomPayload payload = assertInstanceOf(ClientboundCustomPayload.class,
				packets.decode(new ClientboundCustomPayloadPacket(Key.key("example:sync"), PAYLOAD)));

		assertEquals(me.whereareiam.anvil.player.api.model.Key.of("example", "sync"), payload.channel());
		assertArrayEquals(PAYLOAD, payload.payload());
	}

	@Test
	void encodesAPayloadOnItsChannel() {
		ServerboundCustomPayloadPacket sent = assertInstanceOf(ServerboundCustomPayloadPacket.class,
				packets.encode(new ServerboundCustomPayload(me.whereareiam.anvil.player.api.model.Key.of("example", "action"),
						PAYLOAD)));

		assertEquals(Key.key("example:action"), sent.getChannel());
		assertArrayEquals(PAYLOAD, sent.getData());
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesBothDirectionsOfCustomPayloads() {
		assertEquals(Set.of(ClientboundCustomPayload.class, ServerboundCustomPayload.class), packets.packets());
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
