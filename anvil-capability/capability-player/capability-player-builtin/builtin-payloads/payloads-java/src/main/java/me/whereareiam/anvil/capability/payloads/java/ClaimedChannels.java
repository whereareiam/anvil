package me.whereareiam.anvil.capability.payloads.java;

import me.whereareiam.anvil.api.network.model.PayloadChannel;
import me.whereareiam.anvil.api.network.type.ChannelFlow;
import me.whereareiam.anvil.api.network.type.ChannelPhase;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.type.ClientLoader;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The payload channels one player's client claims at every login, by ID: a NeoForge client's channels, each in the
 * phases and the direction it was claimed for, and none for a vanilla client. A mod may register one ID in both
 * phases, so an ID can hold several claims. A channel is found by its full ID, such as {@code example:action}, as
 * NeoForge names it.
 */
final class ClaimedChannels {
	private final String player;
	private final ClientLoader loader;
	private final Map<String, List<PayloadChannel>> claims = new HashMap<>();

	/**
	 * Reads the channels a player's client claims.
	 *
	 * @param player the player's name, which refusals name
	 * @param client the client the player presents itself as
	 */
	ClaimedChannels(@NotNull String player, @NotNull PlayerClient client) {
		this.player = player;
		this.loader = client.loader();
		for (PayloadChannel channel : client.channels())
			claims.computeIfAbsent(channel.id(), ignored -> new ArrayList<>()).add(channel);
	}

	/**
	 * Requires that the player may send a payload on a channel in the game: it claimed the channel in the game phase,
	 * in a direction that carries payloads to the server.
	 *
	 * @param channel the channel's ID
	 * @throws IllegalArgumentException naming why the player may not send on the channel
	 */
	void requireSendable(@NotNull Key channel) {
		List<PayloadChannel> claimed = claims.getOrDefault(channel.toString(), List.of());
		if (claimed.isEmpty() && loader == ClientLoader.VANILLA)
			throw new IllegalArgumentException("Player '" + player + "' is a vanilla client, which claims no payload "
					+ "channel, so it does not send on '" + channel + "'; a NeoForge client claims the channels it was "
					+ "created with");
		if (claimed.isEmpty())
			throw new IllegalArgumentException("Player '" + player + "' did not claim the payload channel '" + channel
					+ "'; it claims only the channels its NeoForge client was created with");

		List<PayloadChannel> inGame = claimed.stream().filter(claim -> claim.phase() == ChannelPhase.PLAY).toList();
		if (inGame.isEmpty())
			throw new IllegalArgumentException("Player '" + player + "' claimed the payload channel '" + channel
					+ "' only for the configuration phase; it sends payloads in the game");
		if (inGame.stream().allMatch(claim -> claim.flow() == ChannelFlow.CLIENTBOUND))
			throw new IllegalArgumentException("The payload channel '" + channel + "' that player '" + player
					+ "' claimed carries payloads only from the server to the client");
	}

	/**
	 * Tells whether the player claimed a channel in a direction that carries payloads to the client.
	 *
	 * @param channel the channel's ID
	 * @return whether the server's payloads on the channel are the player's to receive
	 */
	boolean receives(@NotNull Key channel) {
		return claims.getOrDefault(channel.toString(), List.of()).stream()
				.anyMatch(claim -> claim.flow() != ChannelFlow.SERVERBOUND);
	}
}
