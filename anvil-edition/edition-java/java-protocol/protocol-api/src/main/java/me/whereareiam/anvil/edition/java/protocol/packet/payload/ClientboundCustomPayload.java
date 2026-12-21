package me.whereareiam.anvil.edition.java.protocol.packet.payload;

import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * A custom payload the server sends on a channel, in the configuration or game phase: the server's brand, a plugin's
 * message, or a payload on a mod's channel, which the mod's client code reads. A client reads the channels it knows
 * and leaves the others alone.
 */
@Value
@FieldNameConstants
public class ClientboundCustomPayload implements ClientboundPacket {
	/**
	 * The payload's channel, such as {@code minecraft:brand} or a mod's {@code example:sync}.
	 */
	@NotNull Key channel;
	/**
	 * The payload's bytes after its channel, as the channel's owner wrote them.
	 */
	byte @NotNull [] payload;
}
