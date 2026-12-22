package me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2;

import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.JavaClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.ConfigurationPackets;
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
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory.ComponentItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session.NetworkClientSessions;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.session.ReleaseAnswers;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.world.WorldPackets;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The client segment's adapter for the MCProtocolLib 26.1 release: the 1.21 {@link JavaClient} with the 1.21.11
 * network sessions, whose sessions did not change, and the 1.21.11 packet table but for the interaction, which sends
 * an attack in a packet of its own, the world, whose time carries world clocks, and the connection, whose dimension
 * types name their clock.
 */
public final class McProtocolClientAdapter extends JavaClient<ClientSession> {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ComponentItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftCodec.CODEC.getProtocolVersion());

	/**
	 * Creates the client of the MCProtocolLib 26.1 release.
	 */
	public McProtocolClientAdapter() {
		super(new NetworkClientSessions(TEXT, ReleaseAnswers::new), McProtocolClientAdapter::packets);
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 26.1 release.
	 *
	 * @return the 1.21.11 translations with this release's interaction translation
	 */
	public static @NotNull PacketTable<Packet> packets(@NotNull PacketDemand demand) {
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
