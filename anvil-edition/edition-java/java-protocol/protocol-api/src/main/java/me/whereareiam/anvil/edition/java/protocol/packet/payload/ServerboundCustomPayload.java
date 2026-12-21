package me.whereareiam.anvil.edition.java.protocol.packet.payload;

import lombok.Value;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * A custom payload the client sends on a channel, in the configuration or game phase: the client's brand, a plugin's
 * message, or a payload on a mod's channel, which the mod's server code handles. A server refuses a payload of more
 * than 32767 bytes.
 */
@Value
public class ServerboundCustomPayload implements ServerboundPacket {
	/**
	 * The payload's channel, such as {@code minecraft:brand} or a mod's {@code example:action}.
	 */
	@NotNull Key channel;
	/**
	 * The payload's bytes after its channel, as the channel's owner reads them.
	 */
	byte @NotNull [] payload;
}
