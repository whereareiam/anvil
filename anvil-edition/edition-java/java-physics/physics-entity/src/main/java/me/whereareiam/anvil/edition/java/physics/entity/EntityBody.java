package me.whereareiam.anvil.edition.java.physics.entity;

import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.edition.java.physics.EntityRules;
import me.whereareiam.anvil.edition.java.physics.entity.placement.EntityDimensions;
import me.whereareiam.anvil.edition.java.physics.entity.placement.EntityPlacement;
import me.whereareiam.anvil.edition.java.physics.geometry.Coordinates;
import me.whereareiam.anvil.edition.java.physics.geometry.Vector;
import me.whereareiam.anvil.edition.java.physics.type.EntityBehaviour;
import me.whereareiam.anvil.edition.java.physics.world.BlockReader;
import me.whereareiam.anvil.edition.java.physics.world.EntityContext;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.ChunkPosition;
import org.jetbrains.annotations.NotNull;

/**
 * The state of an entity that its physics shares, as vanilla's {@code Entity} keeps it: its level, its placement
 * (position, bounding box, dimensions and view), its velocity, and its contact with the blocks (ground and collision
 * flags, fall distance and the block it stands on). Its public non-final methods are the points where vanilla's
 * subclasses change how an entity moves; the defaults are {@code Entity}'s, and a subclass overrides them as
 * {@code Player} and {@code LocalPlayer} do.
 *
 * <p>Not thread-safe; its owner serializes ticks and placements.</p>
 */
@Getter
@Setter
public class EntityBody {
	private final @NotNull EntityRules rules;
	/**
	 * The blocks the entity moves among ({@code Entity.level}).
	 */
	private final @NotNull BlockReader level;
	/**
	 * Where the entity is and how it faces.
	 */
	private final @NotNull EntityPlacement placement;
	/**
	 * How the entity touches the blocks.
	 */
	private final @NotNull BlockContact contact = new BlockContact();
	/**
	 * The velocity in blocks per tick ({@code deltaMovement}).
	 */
	private @NotNull Vector deltaMovement = Vector.ZERO;
	private boolean firstTick = true;
	/**
	 * Whether the entity moves through blocks ({@code noPhysics}).
	 */
	private boolean noPhysics;
	/**
	 * Whether the entity's shift key is down ({@code Entity.isShiftKeyDown}), which makes it descend through
	 * scaffolding and step carefully on slime; {@code LocalPlayer} reads its held keys instead.
	 */
	private boolean shiftKeyDown;

	/**
	 * Creates the body of an entity at the world's origin.
	 *
	 * @param rules the behaviours of the client's version
	 * @param level the blocks the entity moves among
	 * @param dimensions the entity's size
	 */
	public EntityBody(@NotNull EntityRules rules, @NotNull BlockReader level, @NotNull EntityDimensions dimensions) {
		this.rules = rules;
		this.level = level;
		this.placement = new EntityPlacement(dimensions);
	}

	/**
	 * Tells whether entities of the client's version behave so.
	 *
	 * @param behaviour the behaviour
	 * @return whether the client's version has it
	 */
	public boolean has(@NotNull EntityBehaviour behaviour) {
		return rules.has(behaviour);
	}

	/**
	 * Returns what the blocks' collision shapes may depend on of the entity now ({@code CollisionContext.of}).
	 *
	 * @return the entity's collision context
	 */
	public @NotNull EntityContext context() {
		return new EntityContext(placement.position().y, shiftKeyDown(), contact.fallDistance());
	}

	/**
	 * Adds to the velocity.
	 *
	 * @param dx the east-west addend
	 * @param dy the vertical addend
	 * @param dz the north-south addend
	 */
	public void addDeltaMovement(double dx, double dy, double dz) {
		deltaMovement = deltaMovement.add(dx, dy, dz);
	}

	/**
	 * Returns the chunk column the entity is in.
	 *
	 * @return the column's position
	 */
	public @NotNull ChunkPosition chunk() {
		Vector position = placement.position();
		return ChunkPosition.containing(Coordinates.floor(position.x), Coordinates.floor(position.z));
	}

	/**
	 * Returns the block coordinates of the entity's feet ({@code Entity.blockPosition}).
	 *
	 * @return the east-west, height and north-south block coordinates
	 */
	public int @NotNull [] blockPosition() {
		Vector position = placement.position();
		return new int[] {Coordinates.floor(position.x), Coordinates.floor(position.y), Coordinates.floor(position.z)};
	}

	/**
	 * Tells whether the entity spectates ({@code Entity.isSpectator}), as a player in spectator mode does.
	 *
	 * @return {@code false} by default
	 */
	public boolean spectator() {
		return false;
	}

	/**
	 * Tells whether flowing fluids push the entity ({@code Entity.isPushedByFluid}); a flying player is not pushed.
	 *
	 * @return {@code true} by default
	 */
	public boolean pushedByFluid() {
		return true;
	}

	/**
	 * Tells whether the entity lands on a bouncy block without bouncing ({@code Entity.isSuppressingBounce}), as a
	 * sneaking player does.
	 *
	 * @return {@code false} by default
	 */
	public boolean suppressingBounce() {
		return false;
	}

	/**
	 * How high the entity steps up onto what stops it ({@code Entity.maxUpStep}).
	 *
	 * @return {@code 0} for an entity that does not step
	 */
	public float maxUpStep() {
		return 0.0F;
	}

	/**
	 * The factor of the entity's velocity after a movement, from the factor the blocks give
	 * ({@code Entity.getBlockSpeedFactor}), which {@code LivingEntity} eases by its movement efficiency.
	 *
	 * @param blockFactor the speed factor of the blocks in and below the entity
	 * @return the factor to apply
	 */
	public float blockSpeedFactor(float blockFactor) {
		return blockFactor;
	}

	/**
	 * Shortens a movement that would take the entity off an edge ({@code Entity.maybeBackOffFromEdge}).
	 *
	 * @param movement the movement
	 * @return the movement unchanged by default
	 */
	public @NotNull Vector maybeBackOffFromEdge(@NotNull Vector movement) {
		return movement;
	}

	/**
	 * Tells whether a movement that hit a wall only grazes it ({@code Entity.isHorizontalCollisionMinor}).
	 *
	 * @param movement the movement after collisions
	 * @return {@code false} by default
	 */
	public boolean isHorizontalCollisionMinor(@NotNull Vector movement) {
		return false;
	}
}
