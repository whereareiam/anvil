package me.whereareiam.anvil.edition.java.protocol.packet.connection;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.type.player.GameMode;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * The server respawns the player or moves it to another dimension, and the client replaces its screens with the new
 * level. The protocol models the level the player is in afterwards of the packet's fields.
 */
@Value
@FieldNameConstants
@Builder
public class ClientboundRespawn implements ClientboundPacket {
	/**
	 * The key of the level the player is in after the respawn, with its namespace, such as {@code minecraft:the_nether};
	 * the same key as before when the player respawns in the level it was in.
	 */
	@NotNull Key dimension;
	/**
	 * The type of the dimension the player is in after the respawn.
	 */
	@NotNull DimensionType dimensionType;
	/**
	 * Whether the level is a debug world.
	 */
	boolean debug;
	/**
	 * Whether the level is a superflat world.
	 */
	boolean flat;
	/**
	 * The game mode the player is in.
	 */
	@Builder.Default
	@NotNull GameMode gameMode = GameMode.SURVIVAL;
}
