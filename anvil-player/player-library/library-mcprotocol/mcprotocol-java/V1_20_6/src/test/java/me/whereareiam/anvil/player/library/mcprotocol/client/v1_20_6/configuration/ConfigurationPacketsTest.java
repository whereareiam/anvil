package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration;

import me.whereareiam.anvil.edition.java.protocol.configuration.ClientboundRegistryData;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import net.kyori.adventure.key.Key;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConfigurationPacketsTest {
	private final SynchronizedRegistries registries = new SynchronizedRegistries();
	private final ConfigurationPackets packets = new ConfigurationPackets(registries);

	@Test
	void decodesTheDialogRegistryInRegistryOrder() {
		ClientboundRegistryDataPacket registry = new ClientboundRegistryDataPacket(Key.key("minecraft:dialog"), List.of(
				new RegistryEntry(Key.key("minecraft:server_links"), null),
				new RegistryEntry(Key.key("example:rules"), NbtMap.builder()
						.putString("type", "minecraft:notice")
						.putString("title", "Rules")
						.build())
		));

		assertEquals(new ClientboundRegistryData(me.whereareiam.anvil.player.api.model.Key.minecraft("dialog"), List.of(
				new me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry(
						me.whereareiam.anvil.player.api.model.Key.minecraft("server_links"), null),
				new me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry(
						me.whereareiam.anvil.player.api.model.Key.of("example", "rules"), NbtCompound.builder()
						.put("type", new NbtString("minecraft:notice"))
						.put("title", new NbtString("Rules"))
						.build())
		)), packets.decode(registry));
	}

	@Test
	void decodesEveryOtherRegistryAsWell() {
		ClientboundRegistryDataPacket registry = new ClientboundRegistryDataPacket(Key.key("minecraft:dimension_type"), List.of(
				new RegistryEntry(Key.key("minecraft:overworld"), NbtMap.builder().putInt("height", 384).build())
		));

		assertEquals(new ClientboundRegistryData(me.whereareiam.anvil.player.api.model.Key.minecraft("dimension_type"), List.of(
				new me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry(
						me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"),
						NbtCompound.EMPTY.with("height", new NbtInt(384)))
		)), packets.decode(registry));
	}

	@Test
	void recordsEachRegistryForThePacketsThatNameItsEntriesById() {
		packets.decode(new ClientboundRegistryDataPacket(Key.key("minecraft:world_clock"), List.of(
				new RegistryEntry(Key.key("minecraft:overworld"), null),
				new RegistryEntry(Key.key("minecraft:the_end"), null)
		)));

		var expected = new me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry(
				me.whereareiam.anvil.player.api.model.Key.minecraft("the_end"),
				null);
		assertEquals(expected, registries.entry(me.whereareiam.anvil.player.api.model.Key.minecraft("world_clock"), 1));
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesTheRegistryData() {
		assertEquals(Set.of(ClientboundRegistryData.class), packets.packets());
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
