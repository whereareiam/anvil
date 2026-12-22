package me.whereareiam.anvil.player.library.mcprotocol.client.v26_3;

import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.JavaClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.PayloadPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity.EffectPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.entity.AttributePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.TextTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.chat.ChatPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.chat.CommandPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.chat.DialogPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.connection.CookiePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory.ComponentItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session.NetworkClientSessions;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.world.WorldPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.configuration.ConfigurationPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.session.ReleaseAnswers;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;

import java.util.List;

/**
 * The client segment's adapter for the MCProtocolLib 26.3 release: the chain's {@link JavaClient} with the 1.21.11
 * network sessions, which answer teleports through this release's {@link ReleaseAnswers}, and the 26.1 packet table
 * with this release's configuration, entity and interaction translations.
 */
public final class McProtocolClientAdapter extends JavaClient<ClientSession> {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ComponentItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftCodec.CODEC.getProtocolVersion());

	/**
	 * Creates the client of the MCProtocolLib 26.3 release.
	 */
	public McProtocolClientAdapter() {
		super(new NetworkClientSessions(TEXT, ReleaseAnswers::new), McProtocolClientAdapter::packets);
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 26.3 release.
	 *
	 * @return the 26.1 translations with this release's configuration, entity and interaction translations
	 */
	static PacketTable<Packet> packets(PacketDemand demand) {
		SynchronizedRegistries registries = new SynchronizedRegistries();
		ConnectionLevel level = new ConnectionLevel();
		return new PacketTable<>(List.of(
				new AttributePackets(),
				new BorderPackets(),
				new ChatPackets(TEXT),
				new ChunkPackets(level, demand),
				new CommandPackets(REGISTRIES),
				new ConfigurationPackets(registries),
				new ConnectionPackets(registries, level),
				new CookiePackets(),
				new DialogPackets(),
				new EffectPackets(REGISTRIES),
				new EntityPackets(TEXT, ITEMS, REGISTRIES),
				new HealthPackets(TEXT),
				new InteractionPackets(),
				new InventoryPackets(TEXT, ITEMS, REGISTRIES),
				new PayloadPackets(),
				new PlayerPackets(),
				new OverlayPackets(TEXT),
				new SoundPackets(),
				new WorldPackets(registries)
		));
	}
}
