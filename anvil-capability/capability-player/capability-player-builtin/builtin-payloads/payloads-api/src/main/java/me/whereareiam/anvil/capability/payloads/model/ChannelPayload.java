package me.whereareiam.anvil.capability.payloads.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * A custom payload on a payload channel: the channel's ID and the payload's bytes after it, as the mod that registered
 * the channel writes and reads them.
 */
@Value
public class ChannelPayload {
	/**
	 * The channel's ID, with its namespace, such as {@code example:action}.
	 */
	@NotNull Key channel;
	/**
	 * The payload's bytes, without the channel.
	 */
	byte @NotNull [] payload;
}
