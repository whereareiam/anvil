package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1;

import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.JavaClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.TextTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.ChatPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.CommandPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.ConfigurationPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.CookiePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.PayloadPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity.EffectPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ComponentItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.world.WorldPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.entity.AttributePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_1.session.TcpClientSessions;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The client segment's adapter for the MCProtocolLib 1.21.1 release: the 1.20.6 {@link JavaClient} with the release's
 * TCP sessions, whose profiles and session service MCProtocolLib now brings itself, and the 1.20.6 packet table but
 * for the interaction, whose item use carries the view, and the attributes, whose modifiers are named by keys.
 */
public final class McProtocolClientAdapter extends JavaClient<Session> {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ComponentItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new RegistryTranslator(MinecraftCodec.CODEC.getProtocolVersion());

	/**
	 * Creates the client of the MCProtocolLib 1.21.1 release.
	 */
	public McProtocolClientAdapter() {
		super(new TcpClientSessions(TEXT), McProtocolClientAdapter::packets);
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 1.21.1 release.
	 *
	 * @return the 1.20.6 translations with this release's interaction and attribute translations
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
				new EffectPackets(REGISTRIES),
				new EntityPackets(TEXT, ITEMS, REGISTRIES),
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
