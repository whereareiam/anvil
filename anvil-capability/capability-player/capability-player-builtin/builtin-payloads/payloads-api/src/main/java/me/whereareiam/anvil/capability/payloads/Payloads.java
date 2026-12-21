package me.whereareiam.anvil.capability.payloads;

import me.whereareiam.anvil.api.player.PlayerCapability;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Sends and observes the custom payloads of the mods a NeoForge client claims to have, as the mods' client code would:
 * a mod's packet, written as the mod writes it, on the mod's payload channel.
 *
 * <p>A NeoForge player claims the payload channels it was created with ({@code PlayerClient.neoforge(channels)}),
 * such as the channels a NeoForge server registered, which its {@code Network} capability lists. The player sends a
 * payload only on a channel it claimed that carries payloads to the server in the game phase, and only while it is in
 * the game; a vanilla player claims no channel. The server's mod then handles the payload as it handles one from a
 * client with the mod.</p>
 *
 * <p>The payloads the server sends on a channel the player claimed are kept, in order and across reconnects; the
 * player runs no mod code, so it reads none of them. A test reads them with {@link #received()} or waits for them
 * through a {@link #watch()}.</p>
 *
 * <pre>{@code
 * Payloads payloads = alice.capability(Payloads.class);
 * PayloadWatch answers = payloads.watch();
 * payloads.send(Key.of("example", "action"), new byte[]{1, 42});
 * ChannelPayload answer = answers.received(Key.of("example", "result"), Duration.ofSeconds(10));
 * }</pre>
 */
public interface Payloads extends PlayerCapability {
	/**
	 * Largest payload, in bytes, a player sends, as the game limits what a server accepts from a client.
	 */
	int MAX_PAYLOAD = 32767;

	/**
	 * Sends a payload on a channel on the player's current connection. The bytes are the payload's body after the
	 * channel, exactly as the channel's mod reads them; the capability does not interpret them.
	 *
	 * @param channel the channel's ID, such as {@code example:action}
	 * @param payload the payload's bytes, at most {@link #MAX_PAYLOAD}; the capability sends a copy
	 * @throws IllegalArgumentException when the payload is larger than {@link #MAX_PAYLOAD}
	 * @throws IllegalStateException when the player refuses to send it: it did not claim the channel, the channel does
	 * not carry payloads to the server in the game phase, or the player is not in the game
	 */
	void send(@NotNull Key channel, byte @NotNull [] payload);

	/**
	 * Returns every payload the server sent on a channel the player claimed, in order and across reconnects, without
	 * waiting.
	 *
	 * @return immutable snapshot of the received payloads
	 */
	@NotNull List<ChannelPayload> received();

	/**
	 * Starts following the payloads the server sends on claimed channels from now on. Each watch keeps its own
	 * position, so several can follow the same player independently.
	 *
	 * <pre>{@code
	 * PayloadWatch answers = payloads.watch();
	 * payloads.send(Key.of("example", "action"), request);
	 * ChannelPayload answer = answers.received(Key.of("example", "result"), Duration.ofSeconds(10));
	 * }</pre>
	 *
	 * @return a watch that starts after the last payload received so far
	 */
	@NotNull PayloadWatch watch();
}
