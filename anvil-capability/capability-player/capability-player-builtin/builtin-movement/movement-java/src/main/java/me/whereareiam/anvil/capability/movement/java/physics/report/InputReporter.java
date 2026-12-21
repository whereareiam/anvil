package me.whereareiam.anvil.capability.movement.java.physics.report;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.movement.java.physics.player.PlayerBody;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerState;
import me.whereareiam.anvil.capability.movement.model.MovementInput;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerInput;
import me.whereareiam.anvil.edition.java.protocol.type.player.PlayerCommandAction;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Decides what the vanilla client tells the server of its held keys after each tick of its player and remembers what
 * it told, as {@code LocalPlayer.tick} and {@code sendPosition} do: the held keys when they changed, where the release
 * carries them ({@code ServerboundPlayerInput}), sprinting when it changed, and sneaking when it changed where the
 * release has no input packet.
 */
@RequiredArgsConstructor
final class InputReporter {
	/**
	 * What the server set of the player, which names its entity.
	 */
	private final @NotNull PlayerState state;
	/**
	 * Whether the release carries the held keys, which then also tell sneaking.
	 */
	private final boolean inputPackets;

	private boolean wasSprinting;
	private boolean wasSneaking;
	private @NotNull MovementInput lastSentInput = MovementInput.NONE;

	/**
	 * Adds the packets that tell the server what changed of the held keys, in the order the client sends them, and
	 * remembers what they tell.
	 */
	void report(@NotNull PlayerBody player, @NotNull List<ServerboundPacket> packets) {
		MovementInput keys = player.keys();
		if (inputPackets && !keys.equals(lastSentInput)) {
			packets.add(input(keys));
			lastSentInput = keys;
		}
		if (player.sprinting() != wasSprinting) {
			wasSprinting = player.sprinting();
			packets.add(command(wasSprinting ? PlayerCommandAction.START_SPRINTING : PlayerCommandAction.STOP_SPRINTING));
		}
		if (!inputPackets && keys.sneak() != wasSneaking) {
			wasSneaking = keys.sneak();
			packets.add(command(wasSneaking ? PlayerCommandAction.PRESS_SHIFT_KEY : PlayerCommandAction.RELEASE_SHIFT_KEY));
		}
	}

	private @NotNull ServerboundPacket command(@NotNull PlayerCommandAction action) {
		EntityId entityId = state.entityId();
		if (entityId == null) throw new IllegalStateException("The player has not joined a level on its connection");

		return new ServerboundPlayerCommand(entityId, action);
	}

	private static @NotNull ServerboundPacket input(@NotNull MovementInput keys) {
		return ServerboundPlayerInput.builder()
				.forward(keys.forward())
				.backward(keys.backward())
				.left(keys.left())
				.right(keys.right())
				.jump(keys.jump())
				.shift(keys.sneak())
				.sprint(keys.sprint())
				.build();
	}
}
