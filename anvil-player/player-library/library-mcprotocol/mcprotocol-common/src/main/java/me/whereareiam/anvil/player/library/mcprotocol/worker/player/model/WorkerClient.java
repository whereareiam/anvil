package me.whereareiam.anvil.player.library.mcprotocol.worker.player.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import me.whereareiam.anvil.api.network.model.PayloadChannel;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.type.ClientLoader;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Client a worker player presents itself as: its mod loader and the payload channels it claims, none for a vanilla
 * client.
 */
@Value
@Builder
@Jacksonized
public class WorkerClient {
	@NotNull ClientLoader loader;
	@NotNull
	@Singular
	List<WorkerChannel> channels;

	/**
	 * Carries a player's client to its worker.
	 *
	 * @param client the client the player presents itself as
	 * @return the same client as the worker reads it
	 */
	public static @NotNull WorkerClient of(@NotNull PlayerClient client) {
		List<WorkerChannel> channels = client.channels().stream()
				.map(channel -> WorkerChannel.builder()
						.id(channel.id())
						.version(channel.version())
						.phase(channel.phase())
						.flow(channel.flow())
						.optional(channel.optional())
						.build())
				.toList();

		return WorkerClient.builder().loader(client.loader()).channels(channels).build();
	}

	/**
	 * Returns the client this worker player presents itself as.
	 *
	 * @return the player's client
	 */
	public @NotNull PlayerClient toClient() {
		if (loader == ClientLoader.VANILLA) return PlayerClient.vanilla();

		return PlayerClient.neoforge(channels.stream()
				.map(channel -> PayloadChannel.builder()
						.id(channel.id())
						.version(channel.version())
						.phase(channel.phase())
						.flow(channel.flow())
						.optional(channel.optional())
						.build())
				.toList());
	}
}
