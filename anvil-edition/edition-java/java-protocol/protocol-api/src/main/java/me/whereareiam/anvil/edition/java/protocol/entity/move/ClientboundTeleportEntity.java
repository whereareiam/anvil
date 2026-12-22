package me.whereareiam.anvil.edition.java.protocol.entity.move;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.type.Relative;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * The server places an entity and turns it. Releases before Minecraft 1.21.2 teleport absolutely, so they name no
 * relative coordinate or angle.
 */
@Value
@FieldNameConstants
@Builder
public class ClientboundTeleportEntity implements ClientboundPacket {
	/**
	 * The entity's protocol ID.
	 */
	@NotNull EntityId entityId;
	/**
	 * The new position, each coordinate named in {@link #relatives} added to the current one.
	 */
	@NotNull Vec3d position;
	/**
	 * The new horizontal direction in degrees, added to the current one when {@link #relatives} names it.
	 */
	float yaw;
	/**
	 * The new vertical direction in degrees, added to the current one when {@link #relatives} names it.
	 */
	float pitch;
	/**
	 * The coordinates and angles that are relative to the current ones.
	 */
	@NotNull Set<Relative> relatives;
}
