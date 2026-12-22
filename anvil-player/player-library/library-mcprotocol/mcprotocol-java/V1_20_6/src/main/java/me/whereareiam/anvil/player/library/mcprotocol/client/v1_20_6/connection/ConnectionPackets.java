package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection;

import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import org.jetbrains.annotations.NotNull;

/**
 * The connection moments of the MCProtocolLib releases from 1.20.5 until 1.21.11, whose dimension types name no world
 * clock and tell fast lava by their {@code ultrawarm} flag.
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
	protected boolean fastLava(@NotNull Key key, @NotNull NbtCompound description) {
		return ultrawarm(key, description);
	}
}
