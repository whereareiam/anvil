package me.whereareiam.anvil.capability.movement.java.physics.server;

import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.edition.java.physics.living.attribute.AttributeMap;
import me.whereareiam.anvil.edition.java.physics.living.effect.Effects;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundRemoveMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateAttributes;
import me.whereareiam.anvil.edition.java.protocol.packet.entity.state.ClientboundUpdateMobEffect;
import me.whereareiam.anvil.edition.java.protocol.packet.health.ClientboundPlayerCombatKill;
import me.whereareiam.anvil.edition.java.protocol.packet.health.ClientboundSetHealth;
import me.whereareiam.anvil.edition.java.protocol.type.player.GameMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What the server set of the player's own entity, as the vanilla client follows it: the entity's ID from the login,
 * its game mode and abilities ({@link PlayerAbilities}), the food level, the attributes and effects of the own entity,
 * and its death, from a health of zero or less or the player's combat kill until it respawns. A login and a respawn
 * make a new player, as the vanilla client creates one: default abilities and food, no effects, and, after a respawn,
 * the attributes' base values without their modifiers.
 *
 * <p>Not thread-safe; its owner serializes packets and ticks.</p>
 */
@Getter
public final class PlayerState {
	private static final int DEFAULT_FOOD = 20;

	private final @NotNull AttributeMap attributes;
	private final @NotNull Effects effects = new Effects();
	/**
	 * The player's game mode and abilities.
	 */
	private final @NotNull PlayerAbilities abilities = new PlayerAbilities();
	/**
	 * The protocol ID of the player's own entity, which the server may choose negative, or {@code null} until the
	 * player joined a level on its current connection.
	 */
	private @Nullable EntityId entityId;
	@Getter(AccessLevel.NONE)
	private int food = DEFAULT_FOOD;
	private boolean dead;

	/**
	 * Creates the state of a player that has not joined a level.
	 *
	 * @param version the client's Minecraft version
	 */
	public PlayerState(@NotNull MinecraftVersion version) {
		this.attributes = new AttributeMap(version, PlayerAttributes.supplier());
	}

	/**
	 * Follows a login: a new player with the login's entity ID and game mode.
	 *
	 * @param login the login
	 */
	public void login(@NotNull ClientboundLogin login) {
		entityId = login.entityId();
		attributes.reset();
		renew(login.gameMode());
	}

	/**
	 * Follows a respawn: a new player in the respawn's game mode, alive again.
	 *
	 * @param respawn the respawn
	 */
	public void respawn(@NotNull ClientboundRespawn respawn) {
		attributes.keepBaseValues();
		renew(respawn.gameMode());
	}

	/**
	 * Forgets the entity, whose connection ended.
	 */
	public void disconnected() {
		entityId = null;
	}

	/**
	 * Takes the player's health and food; a health of zero or less is death.
	 *
	 * @param health the health
	 */
	public void health(@NotNull ClientboundSetHealth health) {
		food = health.food();
		if (health.health() <= 0.0F) dead = true;
	}

	/**
	 * Follows the combat kill of an entity, which is the player's death when it names the player's own entity.
	 *
	 * @param kill the kill
	 */
	public void combatKill(@NotNull ClientboundPlayerCombatKill kill) {
		if (own(kill.playerId())) dead = true;
	}

	/**
	 * Takes the attributes the server sends for an entity, when it is the player's own.
	 *
	 * @param update the attributes
	 */
	public void attributes(@NotNull ClientboundUpdateAttributes update) {
		if (own(update.entityId())) attributes.update(update.attributes());
	}

	/**
	 * Takes an effect the server gives an entity, when it is the player's own.
	 *
	 * @param effect the effect
	 */
	public void effect(@NotNull ClientboundUpdateMobEffect effect) {
		if (own(effect.entityId())) effects.add(effect.effect(), effect.amplifier());
	}

	/**
	 * Takes away an effect of an entity, when it is the player's own.
	 *
	 * @param effect the removal
	 */
	public void removeEffect(@NotNull ClientboundRemoveMobEffect effect) {
		if (own(effect.entityId())) effects.remove(effect.effect());
	}

	/**
	 * Tells whether an entity ID is the player's own.
	 *
	 * @param id the entity's ID
	 * @return whether it is the player's entity
	 */
	public boolean own(@NotNull EntityId id) {
		return id.equals(entityId);
	}

	/**
	 * Tells whether the player has the food to sprint ({@code hasEnoughFoodToDoExhaustiveManoeuvres}): more than six
	 * food points, or abilities that let it fly.
	 *
	 * @return whether it may sprint for its food
	 */
	public boolean hasEnoughFood() {
		return food > 6.0F || abilities.mayFly();
	}

	private void renew(@NotNull GameMode mode) {
		effects.clear();
		dead = false;

		food = DEFAULT_FOOD;
		abilities.renew(mode);
	}
}
