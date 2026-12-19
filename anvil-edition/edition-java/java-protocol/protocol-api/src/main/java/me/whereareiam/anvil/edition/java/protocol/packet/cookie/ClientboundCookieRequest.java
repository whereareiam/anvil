package me.whereareiam.anvil.edition.java.protocol.packet.cookie;

import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * The server's request for the cookie the client holds under a key, in the login, configuration or game phase. The
 * client answers every request with {@link ServerboundCookieResponse}. Releases before Minecraft 1.20.5 have no
 * cookies.
 */
@Value
@FieldNameConstants
public class ClientboundCookieRequest implements ClientboundPacket {
	/**
	 * The requested key, such as {@code minecraft:ticket}.
	 */
	@NotNull Key key;
}
