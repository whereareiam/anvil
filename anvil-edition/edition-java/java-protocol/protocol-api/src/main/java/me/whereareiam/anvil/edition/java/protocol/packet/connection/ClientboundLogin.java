package me.whereareiam.anvil.edition.java.protocol.packet.connection;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.type.player.GameMode;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The server lets the player join the game, after login or configuration, and the client replaces its screens with
 * the level. The protocol models the player's entity ID, the server's levels, whether it is hardcore, the level the
 * player joins and whether the client shows a death screen of the packet's fields.
 */
@Value
@FieldNameConstants
@Builder
public class ClientboundLogin implements ClientboundPacket {
	/**
	 * The protocol ID of the player's own entity, which entities riding the player name as their vehicle.
	 */
	@NotNull EntityId entityId;
	/**
	 * The keys of every level the server has, with their namespaces, in the server's order.
	 */
	@NotNull @Singular List<Key> levels;
	/**
	 * Whether the server is in hardcore mode, where a player who dies cannot respawn.
	 */
	boolean hardcore;
	/**
	 * The key of the level the player joins, with its namespace, such as {@code minecraft:overworld}: the dimension
	 * as the server names it, which on a server with several worlds of one dimension type tells them apart.
	 */
	@NotNull Key dimension;
	/**
	 * The type of the dimension the player joins.
	 */
	@NotNull DimensionType dimensionType;
	/**
	 * Whether the level is a debug world, which shows every block state and cannot be changed.
	 */
	boolean debug;
	/**
	 * Whether the level is a superflat world, which the client renders with a lower horizon.
	 */
	boolean flat;
	/**
	 * The game mode the player is in.
	 */
	@Builder.Default
	@NotNull GameMode gameMode = GameMode.SURVIVAL;
	/**
	 * Whether the client shows the death screen when the player dies, until the server changes it with the
	 * {@code IMMEDIATE_RESPAWN} game event. A server whose immediate-respawn rule is on sends {@code false}, and the
	 * client then respawns at once by itself. A login built without it shows the death screen.
	 */
	@Builder.Default
	boolean showDeathScreen = true;
}
