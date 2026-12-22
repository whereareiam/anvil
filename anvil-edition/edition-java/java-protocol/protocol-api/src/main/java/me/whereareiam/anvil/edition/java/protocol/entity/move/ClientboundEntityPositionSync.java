package me.whereareiam.anvil.edition.java.protocol.entity.move;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import org.jetbrains.annotations.NotNull;

/**
 * The server corrects where an entity is and which way it faces, absolutely; releases before Minecraft 1.21.2 send
 * a teleport instead.
 */
@Value
@FieldNameConstants
@Builder
public class ClientboundEntityPositionSync implements ClientboundPacket {
	/**
	 * The entity's protocol ID.
	 */
	@NotNull EntityId entityId;
	/**
	 * The entity's position.
	 */
	@NotNull Vec3d position;
	/**
	 * The horizontal direction the entity faces, in degrees.
	 */
	float yaw;
	/**
	 * The vertical direction the entity faces, in degrees.
	 */
	float pitch;
}
