package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1;

import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.event.session.PacketErrorEvent;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnreadableModValuesTest {
	/** What MCProtocolLib 1.21 reports for a recipe of a mod's serializer: vanilla has 23 recipe serializers. */
	private static final Throwable MOD_RECIPE = new ArrayIndexOutOfBoundsException("Index 40 out of bounds for length 23");

	private final MinecraftProtocol protocol = new MinecraftProtocol(MinecraftCodec.CODEC);
	private final UnreadableModValues values = new UnreadableModValues();

	/**
	 * The library decodes the packets after the server's login packet on the connection's thread before its listeners,
	 * on another thread, are handed the login packet: the server sends its recipes right after it.
	 */
	@Test
	void leavesOutAGamePacketDecodedBeforeAnyListenerWasHandedTheLoginPacket() {
		protocol.setInboundState(ProtocolState.GAME);

		assertTrue(reported(MOD_RECIPE));
	}

	@Test
	void endsTheConnectionForAPacketOfTheConfiguration() {
		protocol.setInboundState(ProtocolState.CONFIGURATION);

		assertFalse(reported(MOD_RECIPE));
	}

	@Test
	void endsTheConnectionForAPacketOfAnotherConfigurationTheServerStarted() {
		protocol.setInboundState(ProtocolState.GAME);
		reported(MOD_RECIPE);
		protocol.setInboundState(ProtocolState.CONFIGURATION);

		assertFalse(reported(MOD_RECIPE));
	}

	/** @return whether the error, reported as the library reports it, is suppressed */
	private boolean reported(Throwable cause) {
		PacketErrorEvent event = new PacketErrorEvent(session(), cause);
		values.packetError(event);

		return event.shouldSuppress();
	}

	private Session session() {
		Class<?>[] types = {Session.class};
		return (Session) Proxy.newProxyInstance(Session.class.getClassLoader(), types, (proxy, method, arguments) -> {
			if (!method.getName().equals("getPacketProtocol")) throw new UnsupportedOperationException(method.getName());

			return protocol;
		});
	}
}
