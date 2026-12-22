package me.whereareiam.anvil.edition.java.protocol.health;

import lombok.Value;
import me.whereareiam.anvil.edition.java.protocol.health.type.ClientCommandAction;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import org.jetbrains.annotations.NotNull;

/**
 * Asks the server to respawn the dead player, as the death screen's respawn button does, or to send the player's
 * statistics.
 */
@Value
public class ServerboundClientCommand implements ServerboundPacket {
	/**
	 * What the client asks for.
	 */
	@NotNull ClientCommandAction action;
}
