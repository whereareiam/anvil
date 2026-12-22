package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2;

import com.github.steveice10.mc.protocol.codec.MinecraftCodec;
import com.github.steveice10.packetlib.event.session.DisconnectedEvent;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTable;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.ChatPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.CommandPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.OverlayPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.connection.ConnectionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.connection.PayloadPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.entity.EntityStatePackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.inventory.InventoryPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.inventory.ItemTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.HealthPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.InteractionPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.player.PlayerPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.BorderPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.ChunkPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.SoundPackets;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.world.WorldPackets;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * The client segment's adapter for the MCProtocolLib 1.18.2 release: the {@link JavaClient} with the release's
 * plain-string disconnect reasons and packet table.
 */
public final class McProtocolClientAdapter extends JavaClient {
	private static final TextTranslator TEXT = new TextTranslator();
	private static final ItemTranslator ITEMS = new ItemTranslator(TEXT);
	private static final RegistryTranslator REGISTRIES = new ReleaseRegistries(MinecraftCodec.CODEC.getProtocolVersion());

	/**
	 * Creates the client of the MCProtocolLib 1.18.2 release.
	 */
	public McProtocolClientAdapter() {
		super(McProtocolClientAdapter::reason, TEXT, McProtocolClientAdapter::packets);
	}

	/**
	 * Reads the reason of a closed connection, which packetlib 2.1 keeps as plain text.
	 *
	 * @param event the closed connection
	 * @return the reason, or an empty text when the connection closed without one
	 */
	public static @NotNull String reason(@NotNull DisconnectedEvent event) {
		return Objects.requireNonNullElse(event.getReason(), "");
	}

	/**
	 * Returns a new packet table of the MCProtocolLib 1.18.2 release.
	 *
	 * @param demand the packets the session wants decoded
	 * @return the release's translations
	 */
	public static @NotNull PacketTable<Packet> packets(@NotNull PacketDemand demand) {
		ConnectionLevel level = new ConnectionLevel();
		return new PacketTable<>(List.of(
				new BorderPackets(),
				new ChatPackets(TEXT),
				new ChunkPackets(level, demand),
				new CommandPackets(),
				new ConnectionPackets(level),
				new EntityPackets(TEXT, ITEMS, REGISTRIES),
				new EntityStatePackets(REGISTRIES),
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
