package me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.connection;

import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection.ConnectionTranslation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The connection moments of the MCProtocolLib releases from 26.1 on, whose dimension types name the world clock their
 * day follows and tell fast lava by their {@code minecraft:gameplay/fast_lava} environment attribute.
 */
public final class ConnectionPackets extends ConnectionTranslation {
	/**
	 * Creates the connection translation of one connection.
	 *
	 * @param registries the connection's registries
	 * @param level the connection's level
	 */
	public ConnectionPackets(@NotNull SynchronizedRegistries registries, @NotNull ConnectionLevel level) {
		super(registries, level);
	}

	@Override
	protected @Nullable Key knownClock(@NotNull Key type) {
		return vanillaClock(type);
	}

	@Override
	protected boolean fastLava(@NotNull Key key, @NotNull NbtCompound description) {
		return fastLavaAttribute(key, description);
	}
}
