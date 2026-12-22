package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection;

import me.whereareiam.anvil.edition.java.protocol.configuration.ClientboundRegistryData;
import me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtByte;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.world.model.Level;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerSpawnInfo;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundKeepAlivePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundStartConfigurationPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionPacketsTest {
	private final SynchronizedRegistries registries = new SynchronizedRegistries();
	private final ConnectionLevel level = new ConnectionLevel();
	private final ConnectionPackets packets = new ConnectionPackets(registries, level);

	@Test
	void recordsTheLevelOfEachRespawnForTheConnectionsOtherTranslations() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), null),
				new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"), null));

		ClientboundRespawn respawn = respawnInto(1);

		assertEquals(Optional.of(new Level(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), respawn.dimensionType())),
				level.current());
	}

	@Test
	void namesTheJoinedLevelsTypeByItsIdInTheRegistryTheConfigurationSynchronized() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), null),
				new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "void"),
				described(0, 128).with("effects", new NbtString("minecraft:the_end"))));

		assertEquals(ClientboundLogin.builder()
				.entityId(new EntityId(42))
				.level(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"))
				.level(me.whereareiam.anvil.player.api.model.Key.minecraft("arena"))
				.hardcore(true)
				.dimension(me.whereareiam.anvil.player.api.model.Key.minecraft("arena"))
				.dimensionType(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.of("example", "void"),
						me.whereareiam.anvil.player.api.model.Key.minecraft("the_end"), 0, 128))
				.flat(true)
				.showDeathScreen(false)
				.build(), packets.decode(new ClientboundLoginPacket(42, true,
				new Key[]{Key.key("minecraft", "overworld"), Key.key("minecraft", "arena")}, 20, 10, 10, false, false, false,
				spawnIn(Key.key("minecraft", "arena"), 1, false, true), false)));
	}

	@Test
	void namesTheGameModeOfEachLoginAndRespawn() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), null));

		ClientboundLogin login = (ClientboundLogin) packets.decode(new ClientboundLoginPacket(42, false,
				new Key[]{Key.key("minecraft", "overworld")}, 20, 10, 10, false, true, false,
				spawnIn(Key.key("minecraft", "overworld"), GameMode.CREATIVE), false));
		ClientboundRespawn respawn = (ClientboundRespawn) packets.decode(new ClientboundRespawnPacket(
				spawnIn(Key.key("minecraft", "overworld"), GameMode.SPECTATOR), false, false));
		ClientboundRespawn adventure = (ClientboundRespawn) packets.decode(new ClientboundRespawnPacket(
				spawnIn(Key.key("minecraft", "overworld"), GameMode.ADVENTURE), false, false));

		assertEquals(me.whereareiam.anvil.edition.java.protocol.player.type.GameMode.CREATIVE, login.gameMode());
		assertEquals(me.whereareiam.anvil.edition.java.protocol.player.type.GameMode.SPECTATOR, respawn.gameMode());
		assertEquals(me.whereareiam.anvil.edition.java.protocol.player.type.GameMode.ADVENTURE, adventure.gameMode());
		assertEquals(me.whereareiam.anvil.edition.java.protocol.player.type.GameMode.SURVIVAL, respawnInto(0).gameMode());
	}

	@Test
	void takesAVanillaTypeWithoutDescriptionFromTheClientsOwnDataPack() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), null),
				new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"), null));

		assertEquals(ClientboundRespawn.builder()
				.dimension(me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"))
				.dimensionType(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"),
						me.whereareiam.anvil.player.api.model.Key.minecraft("the_nether"), 0, 256)
						.toBuilder()
						.fastLava(true)
						.build())
				.debug(true)
				.build(), packets.decode(new ClientboundRespawnPacket(spawnIn(Key.key("minecraft", "the_nether"), 1, true,
				false), false, false)));
		assertEquals(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"),
				me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), -64, 384), respawnInto(0)
				.dimensionType());
	}

	@Test
	void takesTheOverworldsEffectsForADescriptionThatNamesNone() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "plain"), described(-16, 64)));

		assertEquals(DimensionType.withEffects(me.whereareiam.anvil.player.api.model.Key.of("example", "plain"),
				me.whereareiam.anvil.player.api.model.Key.minecraft("overworld"), -16, 64),
				respawnInto(0).dimensionType());
	}

	@Test
	void leavesTheSkyAndShadingOfAModsEffectsUnknown() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "modded"),
				described(0, 256).with("effects", new NbtString("example:fog"))));

		assertEquals(DimensionType.builder().key(me.whereareiam.anvil.player.api.model.Key.of("example",
				"modded")).minY(0).height(256).build(),
				respawnInto(0).dimensionType());
	}

	@Test
	void readsFastLavaFromTheUltrawarmFlagOfADescriptionAndNotFromAnAttributeThisReleaseLacks() {
		NbtCompound attribute = NbtCompound.EMPTY.with("minecraft:gameplay/fast_lava", NbtByte.of(true));
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "hot"),
				described(0, 256).with("ultrawarm", NbtByte.of(true))),
				new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "attributed"),
						described(0, 256).with("attributes", attribute)));

		assertTrue(respawnInto(0).dimensionType().fastLava());
		assertFalse(respawnInto(1).dimensionType().fastLava());
	}

	@Test
	void refusesADescriptionWithoutItsUltrawarmFlag() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "unflagged"),
				NbtCompound.EMPTY.with("min_y", new NbtInt(0))
				.with("height", new NbtInt(256))));

		assertThrows(IllegalStateException.class, () -> respawnInto(0));
	}

	@Test
	void refusesATypeTheConfigurationDidNotList() {
		registries.record(new ClientboundRegistryData(me.whereareiam.anvil.player.api.model.Key.minecraft("dialog"), List.of(
				new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "menu"), NbtCompound.EMPTY))));

		assertThrows(IllegalStateException.class, () -> respawnInto(0));
	}

	@Test
	void refusesATypeNoVanillaClientKnowsSentWithoutItsDescription() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "modded"), null));

		assertThrows(IllegalStateException.class, () -> respawnInto(0));
	}

	@Test
	void refusesADescriptionWithoutBlockHeights() {
		synchronize(new RegistryEntry(me.whereareiam.anvil.player.api.model.Key.of("example", "flat"),
				NbtCompound.EMPTY.with("height", new NbtInt(256))));

		assertThrows(IllegalStateException.class, () -> respawnInto(0));
	}

	@Test
	void decodesReturningToConfigurationAndLeavesOtherPacketsToOtherTranslations() {
		assertEquals(new ClientboundStartConfiguration(), packets.decode(new ClientboundStartConfigurationPacket()));
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesEveryConnectionPacket() {
		assertEquals(Set.of(ClientboundLogin.class, ClientboundRespawn.class, ClientboundStartConfiguration.class),
				packets.packets());
	}

	private void synchronize(RegistryEntry... types) {
		registries.record(new ClientboundRegistryData(me.whereareiam.anvil.player.api.model.Key.minecraft("dimension_type"),
				List.of(types)));
	}

	private ClientboundRespawn respawnInto(int type) {
		return (ClientboundRespawn) packets.decode(new ClientboundRespawnPacket(spawnIn(Key.key("minecraft", "overworld"),
				type, false, false), false, false));
	}

	private static NbtCompound described(int minY, int height) {
		return NbtCompound.EMPTY.with("min_y", new NbtInt(minY)).with("height", new NbtInt(height))
				.with("ultrawarm", NbtByte.of(false));
	}

	private static PlayerSpawnInfo spawnIn(Key level, int type, boolean debug, boolean flat) {
		return new PlayerSpawnInfo(type, level, 0, GameMode.SURVIVAL, GameMode.SURVIVAL, debug, flat, null, 0);
	}

	private static PlayerSpawnInfo spawnIn(Key level, GameMode gameMode) {
		return new PlayerSpawnInfo(0, level, 0, gameMode, GameMode.SURVIVAL, false, false, null, 0);
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
