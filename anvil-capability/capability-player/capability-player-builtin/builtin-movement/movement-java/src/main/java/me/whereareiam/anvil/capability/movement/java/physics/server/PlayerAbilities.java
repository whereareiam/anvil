package me.whereareiam.anvil.capability.movement.java.physics.server;

import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ClientboundPlayerAbilities;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.type.player.GameMode;
import me.whereareiam.anvil.edition.java.protocol.type.world.GameEventType;
import org.jetbrains.annotations.NotNull;

/**
 * The player's game mode and the abilities the server set of it, as the vanilla client follows them: the game mode of
 * the login, each respawn and each {@code CHANGE_GAME_MODE} game event, which set the abilities it implies
 * ({@code GameType.updatePlayerAbilities}), and the abilities the server sends ({@code handlePlayerAbilities}). A new
 * player has the default speeds and does not fly.
 *
 * <p>Not thread-safe; its owner serializes packets and ticks.</p>
 */
@Getter
public final class PlayerAbilities {
	private static final float DEFAULT_FLYING_SPEED = 0.05F;
	private static final float DEFAULT_WALKING_SPEED = 0.1F;

	private @NotNull GameMode gameMode = GameMode.SURVIVAL;
	/**
	 * Whether the player flies, which the client also changes itself when it toggles flight or lands.
	 */
	@Setter
	private boolean flying;
	private boolean mayFly;
	private float flyingSpeed = DEFAULT_FLYING_SPEED;
	/**
	 * The walking speed the server sends, which the vanilla client keeps but never moves by: its movement speed is the
	 * attribute's.
	 */
	private float walkingSpeed = DEFAULT_WALKING_SPEED;

	/**
	 * Follows a game event, of which only a changed game mode concerns movement; the event's value rounds to the game
	 * mode's ID and an unknown ID is survival, as {@code handleGameEvent} and {@code GameType.byId} read it.
	 *
	 * @param event the event
	 */
	public void gameEvent(@NotNull ClientboundGameEvent event) {
		if (event.event() != GameEventType.CHANGE_GAME_MODE) return;

		int id = (int) Math.floor(event.value() + 0.5F);
		gameMode(id >= 0 && id < GameMode.values().length ? GameMode.values()[id] : GameMode.SURVIVAL);
	}

	/**
	 * Takes the abilities the server sends.
	 *
	 * @param abilities the abilities
	 */
	public void update(@NotNull ClientboundPlayerAbilities abilities) {
		flying = abilities.flying();
		mayFly = abilities.mayFly();
		flyingSpeed = abilities.flyingSpeed();
		walkingSpeed = abilities.walkingSpeed();
	}

	/**
	 * Tells whether the player is a spectator, which flies through blocks ({@code Player.noPhysics}).
	 *
	 * @return whether it spectates
	 */
	public boolean isSpectator() {
		return gameMode == GameMode.SPECTATOR;
	}

	/**
	 * Gives a new player, as a login or a respawn makes one, the default abilities of a game mode.
	 */
	void renew(@NotNull GameMode mode) {
		flyingSpeed = DEFAULT_FLYING_SPEED;
		walkingSpeed = DEFAULT_WALKING_SPEED;
		flying = false;
		gameMode(mode);
	}

	/**
	 * Sets the game mode and the abilities it implies, as {@code GameType.updatePlayerAbilities} does.
	 */
	private void gameMode(@NotNull GameMode mode) {
		gameMode = mode;
		mayFly = mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
		if (mode == GameMode.SPECTATOR) flying = true;
		if (!mayFly) flying = false;
	}
}
