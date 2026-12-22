package me.whereareiam.anvil.edition.java.protocol.entity.move;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import org.jetbrains.annotations.NotNull;

/**
 * The server moves an entity by a short distance from where it is.
 */
@Value
@FieldNameConstants
@Builder
public class ClientboundMoveEntityPos implements ClientboundPacket {
	/**
	 * The entity's protocol ID.
	 */
	@NotNull EntityId entityId;
	/**
	 * The change of the entity's position, in blocks.
	 */
	@NotNull Vec3d delta;
}
