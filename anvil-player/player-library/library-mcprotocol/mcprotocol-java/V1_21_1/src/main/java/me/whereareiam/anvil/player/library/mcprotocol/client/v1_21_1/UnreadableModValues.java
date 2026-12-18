package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1;

import org.geysermc.mcprotocollib.network.event.session.PacketErrorEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

/**
 * Keeps a NeoForge client of the MCProtocolLib 1.21.1 release in the game when a packet carries a value its server's
 * mods define: a recipe serializer, an entity data serializer, a particle, an item's data component or a command
 * argument of a mod. The client runs no mod code and cannot read such a value, nor the rest of the packet after it; a
 * NeoForge client with the mods can. The library skips the packet's remaining bytes before it reports the error, so the
 * packet is left out and the next one reads as it should; each kind of failure is reported once, as a warning the host
 * keeps, and the capabilities that would have read the packet miss it. Failures outside the game, while the client logs
 * in or is configured, still end the connection.
 *
 * <p>Whether a packet is a game packet is the state the library decoded it in, read as the error is reported: the
 * library reports it on the connection's thread while it decodes, but hands the packets it decoded to listeners on
 * another thread, so a listener's own note of the server's login packet may come after the packets that follow it. The
 * library stops reading after the packet that ends a phase until its listener has switched the state, so the state
 * read here is that of the packet that failed.</p>
 */
final class UnreadableModValues extends SessionAdapter {
	private final Set<String> reported = new HashSet<>();
	private final MinecraftProtocol protocol;

	/**
	 * @param protocol the protocol of the session the listener is added to, whose state tells a game packet
	 */
	UnreadableModValues(@NotNull MinecraftProtocol protocol) {
		this.protocol = protocol;
	}

	@Override
	public void packetError(PacketErrorEvent event) {
		if (protocol.getInboundState() != ProtocolState.GAME) return;

		event.setSuppress(true);
		Throwable cause = event.getCause();
		String kind = cause.getClass().getSimpleName() + ": " + cause.getMessage();
		if (reported.add(kind))
			System.err.println("[Anvil] Warning: a NeoForge client left out a packet carrying a value of its server's mods it "
					+ "cannot read (" + kind + "); its capabilities miss what that packet said");
	}
}
