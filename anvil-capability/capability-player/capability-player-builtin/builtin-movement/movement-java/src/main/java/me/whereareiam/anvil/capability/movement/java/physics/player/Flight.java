package me.whereareiam.anvil.capability.movement.java.physics.player;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerState;
import me.whereareiam.anvil.edition.java.physics.living.Jumping;
import org.jetbrains.annotations.NotNull;

/**
 * The flight of a player that may fly, as {@code LocalPlayer.aiStep} handles it: toggled by pressing jump twice within
 * seven ticks, which jumps off the ground when it starts there, forced on for a spectator, steered up and down with
 * jump and sneak, and ended by landing. Each time the client starts or stops flying on its own, it tells the server
 * through the abilities packet ({@code onUpdateAbilities}).
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class Flight {
	private static final int DOUBLE_TAP_WINDOW = 7;

	private final @NotNull PlayerBody body;
	/**
	 * The player's jump, with which it starts flying from the ground.
	 */
	private final @NotNull Jumping jumping;
	private int jumpTriggerTime;

	/**
	 * Toggles flight with the jump key of this tick, for a player that may fly.
	 *
	 * @param wasJumping whether the jump key was held in the previous tick
	 */
	void toggle(boolean wasJumping) {
		PlayerState server = body.server();
		if (!server.abilities().mayFly()) return;
		if (server.abilities().isSpectator()) {
			if (server.abilities().flying()) return;

			server.abilities().flying(true);
			body.updateAbilities();
			return;
		}
		if (wasJumping || !body.keys().jump()) return;
		if (jumpTriggerTime == 0) {
			jumpTriggerTime = DOUBLE_TAP_WINDOW;
			return;
		}

		server.abilities().flying(!server.abilities().flying());
		if (server.abilities().flying() && body.contact().onGround()) jumping.jumpFromGround();
		body.updateAbilities();
		jumpTriggerTime = 0;
	}

	/**
	 * Steers a flying player up with jump and down with sneak, by three times its flying speed.
	 */
	void steer() {
		PlayerState server = body.server();
		if (!server.abilities().flying()) return;

		int direction = (body.keys().sneak() ? -1 : 0) + (body.keys().jump() ? 1 : 0);
		if (direction != 0) body.addDeltaMovement(0.0, direction * server.abilities().flyingSpeed() * 3.0F, 0.0);
	}

	/**
	 * Counts the double tap's window down.
	 */
	void countDown() {
		if (jumpTriggerTime > 0) jumpTriggerTime--;
	}

	/**
	 * Lands the flight of a player that is not a spectator and tells the server, after the player's own movement.
	 */
	void land() {
		if (!body.contact().onGround() || !body.server().abilities().flying() || body.server().abilities().isSpectator()) return;

		body.server().abilities().flying(false);
		body.updateAbilities();
	}
}
