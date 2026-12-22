package me.whereareiam.anvil.player.library.mcprotocol.client.v26_3.configuration;

import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.ConfigurationTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Configuration of the MCProtocolLib 26.3 release, which types each registry entry's data as any NBT tag. Every
 * registry the game synchronizes writes its entries as compounds; an entry without data, or with data of another tag,
 * carries none.
 */
public final class ConfigurationPackets extends ConfigurationTranslation {
	/**
	 * Creates the configuration translation of one connection.
	 *
	 * @param registries the connection's registries
	 */
	public ConfigurationPackets(@NotNull SynchronizedRegistries registries) {
		super(registries);
	}

	@Override
	protected @Nullable NbtCompound data(@NotNull RegistryEntry entry) {
		return entry.getData() instanceof NbtMap compound ? compound(compound) : null;
	}
}
