package me.whereareiam.anvil.edition.java.protocol.entity.move;

import lombok.Value;
import lombok.experimental.FieldNameConstants;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.model.Vec3d;
import org.jetbrains.annotations.NotNull;

/**
 * The server sets an entity's velocity, as it does for a player it knocked back or hurt. A vanilla client takes it as
 * the entity's delta movement, its own player's included.
 */
@Value
@FieldNameConstants
public class ClientboundSetEntityMotion implements ClientboundPacket {
	/**
	 * The entity's protocol ID.
	 */
	@NotNull EntityId entityId;
	/**
	 * The entity's new velocity, in blocks per tick.
	 */
	@NotNull Vec3d movement;
}
