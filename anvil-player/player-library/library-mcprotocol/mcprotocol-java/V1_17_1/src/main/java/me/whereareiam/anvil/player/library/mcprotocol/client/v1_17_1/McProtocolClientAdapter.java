package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1;

import com.github.steveice10.mc.protocol.MinecraftConstants;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.JavaClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.TextTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat.ChatPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.connection.PayloadPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.entity.AttributePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.chat.CommandPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.entity.EffectPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.session.ReleaseAnswers;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.world.WorldPackets;

import java.util.List;

/**
 * The client segment's adapter for the MCProtocolLib 1.17.1 release: the 1.16.5 {@link JavaClient} with the release's
 * answers and packet table, which keeps the 1.16.5 attribute, chat, connection, interaction, payload, player and
 * sound translations.
 */
public final class McProtocolClientAdapter extends JavaClient {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftConstants.PROTOCOL_VERSION);

	/**
	 * Creates the client of the MCProtocolLib 1.17.1 release.
	 */
	public McProtocolClientAdapter() {
		super(new ReleaseAnswers(), TEXT, McProtocolClientAdapter::packets);
	}

	/**
	 * Returns the protocol number of the MCProtocolLib 1.17.1 release, which the compiler copies from the release this
	 * adapter compiles against.
	 */
	@Override
	public int protocolNumber() {
		return MinecraftConstants.PROTOCOL_VERSION;
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 1.17.1 release.
	 *
	 * @param demand the packets the session wants decoded
	 * @return the release's translations
	 */
	static PacketTable<Packet> packets(PacketDemand demand) {
		return new PacketTable<>(List.of(
				new AttributePackets(),
				new BorderPackets(),
				new ChatPackets(TEXT),
				new ChunkPackets(demand),
				new CommandPackets(),
				new ConnectionPackets(),
				new EffectPackets(REGISTRIES),
				new EntityPackets(TEXT, ITEMS, REGISTRIES),
				new HealthPackets(TEXT),
				new InteractionPackets(),
				new InventoryPackets(TEXT, ITEMS, REGISTRIES),
				new PayloadPackets(),
				new PlayerPackets(),
				new OverlayPackets(TEXT),
				new SoundPackets(REGISTRIES),
				new WorldPackets()
		));
	}
}
