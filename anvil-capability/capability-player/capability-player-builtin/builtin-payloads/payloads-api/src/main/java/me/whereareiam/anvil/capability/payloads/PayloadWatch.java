package me.whereareiam.anvil.capability.payloads;

import me.whereareiam.anvil.api.model.player.Expectation;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

/**
 * Follows the payloads the server sends on the player's claimed channels from the moment the watch was created. Each
 * wait continues after the payload the previous one found, so a channel the server sends on repeatedly is matched once
 * per wait and never by a payload from before the watch.
 *
 * <pre>{@code
 * PayloadWatch answers = payloads.watch();
 * payloads.send(Key.of("example", "action"), new byte[]{1, 42});
 * ChannelPayload answer = answers.received(Key.of("example", "result"), Duration.ofSeconds(10));
 * }</pre>
 */
public interface PayloadWatch {
	/**
	 * Waits, using the default timeout, for the next payload on a channel.
	 *
	 * @param channel the channel's ID
	 * @return the payload
	 */
	default @NotNull ChannelPayload received(@NotNull Key channel) {
		return received(channel, SimulatedPlayer.DEFAULT_TIMEOUT);
	}

	/**
	 * Waits for the next payload on a channel. The following wait looks only at later payloads.
	 *
	 * @param channel the channel's ID
	 * @param timeout maximum wait
	 * @return the payload
	 * @throws IllegalStateException when the server sends no payload on the channel in time
	 */
	@NotNull ChannelPayload received(@NotNull Key channel, @NotNull Duration timeout);

	/**
	 * Expects that the server sends no payload on a channel for a duration. It fails as soon as the server has sent one
	 * since the previous wait and returns normally once the duration has passed without one. It does not move the
	 * watch.
	 *
	 * @param channel the channel's ID
	 * @param duration how long the server must not send on the channel
	 * @throws IllegalStateException when the server sends a payload on the channel
	 */
	void neverReceived(@NotNull Key channel, @NotNull Duration duration);

	/**
	 * Expects the next payload on a channel, for {@link SimulatedPlayer#awaitFirst}. Once it is met,
	 * {@link #received(Key, Duration)} for the same channel returns the payload at once.
	 *
	 * @param channel the channel's ID
	 * @return expectation met once the server has sent a payload on the channel since the previous wait
	 */
	@NotNull Expectation expectReceived(@NotNull Key channel);

	/**
	 * Returns the payloads received since the previous wait, without waiting or moving the watch.
	 *
	 * @return unread payloads, oldest first
	 */
	@NotNull List<ChannelPayload> unread();
}
