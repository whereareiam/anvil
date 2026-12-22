package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4;

import com.github.steveice10.mc.protocol.codec.MinecraftCodec;
import com.github.steveice10.packetlib.event.session.DisconnectedEvent;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.JavaClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.TextTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.connection.PayloadPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityStatePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.chat.ChatPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.chat.CommandPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.world.WorldPackets;

import java.util.List;

/**
 * The client segment's adapter for the MCProtocolLib 1.19.4 release: the 1.18.2 {@link JavaClient} with the release's
 * component disconnect reasons and packet table, which keeps the 1.18.2 border, entity state, health, inventory,
 * payload, player and overlay translations.
 */
public final class McProtocolClientAdapter extends JavaClient {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new ReleaseRegistries(MinecraftCodec.CODEC.getProtocolVersion());

	/**
	 * Creates the client of the MCProtocolLib 1.19.4 release.
	 */
	public McProtocolClientAdapter() {
		super(McProtocolClientAdapter::reason, TEXT, McProtocolClientAdapter::packets);
	}

	/**
	 * Reads the reason of a closed connection, which the release's packetlib keeps as a component.
	 *
	 * @param event the closed connection
	 * @return the reason flattened to plain text, or an empty text when the connection closed without one
	 */
	static String reason(DisconnectedEvent event) {
		return event.getReason() == null ? "" : TEXT.translate(event.getReason()).plain();
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 1.19.4 release.
	 *
	 * @param demand the packets the session wants decoded
	 * @return the release's translations
	 */
	static PacketTable<Packet> packets(PacketDemand demand) {
		ConnectionLevel level = new ConnectionLevel();
		return new PacketTable<>(List.of(
				new BorderPackets(),
				new ChatPackets(TEXT),
				new ChunkPackets(level, demand),
				new CommandPackets(REGISTRIES),
				new ConnectionPackets(level),
				new EntityPackets(TEXT, ITEMS, REGISTRIES),
				new EntityStatePackets(REGISTRIES),
				new HealthPackets(TEXT),
				new InteractionPackets(),
				new InventoryPackets(TEXT, ITEMS, REGISTRIES),
				new PayloadPackets(),
				new PlayerPackets(),
				new OverlayPackets(TEXT),
				new SoundPackets(),
				new WorldPackets()
		));
	}
}
