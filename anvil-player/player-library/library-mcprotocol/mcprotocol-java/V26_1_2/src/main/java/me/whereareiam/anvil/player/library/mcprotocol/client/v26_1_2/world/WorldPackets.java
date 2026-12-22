package me.whereareiam.anvil.player.library.mcprotocol.client.v26_1_2.world;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry;
import me.whereareiam.anvil.edition.java.protocol.world.ClientboundSetTime;
import me.whereareiam.anvil.edition.java.protocol.world.model.ClockState;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.world.WorldTranslation;
import org.geysermc.mcprotocollib.protocol.data.game.level.ClockNetworkState;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSetTimePacket;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * The world of the MCProtocolLib releases from 26.1 on, whose time carries the state of world clocks, each named by
 * its ID in the {@code minecraft:world_clock} registry, which the translation looks up in the connection's
 * {@link SynchronizedRegistries}. A clock the configuration did not list breaks the protocol, at which a vanilla client
 * disconnects; the translation throws, which makes MCProtocolLib disconnect the session as well.
 */
@RequiredArgsConstructor
public final class WorldPackets extends WorldTranslation {
	private static final Key WORLD_CLOCKS = Key.minecraft("world_clock");

	private final @NotNull SynchronizedRegistries registries;

	@Override
	protected @NotNull ClientboundSetTime time(@NotNull ClientboundSetTimePacket time) {
		ClientboundSetTime.ClientboundSetTimeBuilder translated = ClientboundSetTime.builder().gameTime(time.getGameTime());
		for (Map.Entry<Integer, ClockNetworkState> update : time.getClockUpdates().entrySet()) {
			ClockNetworkState state = update.getValue();
			translated.clockUpdate(clock(update.getKey()),
					new ClockState(state.totalTicks(), state.partialTick(), state.rate()));
		}

		return translated.build();
	}

	private @NotNull Key clock(int id) {
		RegistryEntry clock = registries.entry(WORLD_CLOCKS, id);
		if (clock == null)
			throw new IllegalStateException("The server sent the world clock " + id + ", which its configuration did not list");

		return clock.key();
	}
}
