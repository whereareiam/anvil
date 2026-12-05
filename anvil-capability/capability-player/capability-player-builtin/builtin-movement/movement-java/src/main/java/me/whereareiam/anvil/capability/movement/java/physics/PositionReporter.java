package me.whereareiam.anvil.capability.movement.java.physics;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.movement.java.physics.player.PlayerBody;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerState;
import me.whereareiam.anvil.capability.movement.model.MovementInput;
import me.whereareiam.anvil.capability.movement.model.Position;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.world.Vec3d;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerInput;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPos;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPosRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerStatusOnly;
import me.whereareiam.anvil.edition.java.protocol.type.player.PlayerCommandAction;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides the packets the vanilla client sends after each tick of its player and remembers what they told the server,
 * as {@code LocalPlayer.tick} and {@code sendPosition} do: the held keys when they changed, where the release carries
 * them ({@code ServerboundPlayerInput}), sprinting when it changed, sneaking when it changed where the release has no
 * input packet, and one movement packet: the position when it moved more than {@code 2.0E-4} or every 20 ticks, the
 * rotation when it changed, both together, or the ground state (and, from 1.21.2, the horizontal collision) when only
 * that changed. A new player told nothing, so it remembers the origin, as a new {@code LocalPlayer} does. A player
 * that stands where it was placed, without physics, reports only its movement packet, which repeats the position every
 * 20 ticks.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class PositionReporter {
	private static final double MOVED = 2.0E-4 * 2.0E-4;

	private final @NotNull MovementRules rules;
	/**
	 * What the server set of the player, which names its entity.
	 */
	private final @NotNull PlayerState state;
	/**
	 * Whether the release carries the held keys, which then also tell sneaking.
	 */
	private final boolean inputPackets;

	private @NotNull Position last = Position.builder().build();
	private int positionReminder;
	private boolean lastHorizontalCollision;
	private boolean wasSprinting;
	private boolean wasSneaking;
	private @NotNull MovementInput lastSentInput = MovementInput.NONE;

	/**
	 * Returns the packets for the end of a tick, in the order the client sends them, and remembers what they report.
	 */
	@NotNull List<ServerboundPacket> report(@NotNull PlayerBody player) {
		List<ServerboundPacket> packets = new ArrayList<>();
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

		boolean collision = rules.has(ClientBehaviour.REPORTED_HORIZONTAL_COLLISION) && player.horizontalCollision();
		movement(Position.builder()
				.x(player.position().x)
				.y(player.position().y)
				.z(player.position().z)
				.yaw(player.yaw())
				.pitch(player.pitch())
				.onGround(player.onGround())
				.build(), collision, packets);

		return packets;
	}

	/**
	 * Returns the packets for the end of a tick of a player that stands where it was placed, without physics: the
	 * movement packet alone, as a vanilla client whose player does not move sends it, and remembers what it reports.
	 */
	@NotNull List<ServerboundPacket> standing(@NotNull Position at) {
		List<ServerboundPacket> packets = new ArrayList<>();
		movement(at, false, packets);

		return packets;
	}

	private void movement(@NotNull Position now, boolean collision, @NotNull List<ServerboundPacket> packets) {
		double dx = now.x() - last.x();
		double dy = now.y() - last.y();
		double dz = now.z() - last.z();

		positionReminder++;
		boolean moved = dx * dx + dy * dy + dz * dz > MOVED || positionReminder >= 20;
		boolean turned = now.yaw() != last.yaw() || now.pitch() != last.pitch();
		Packet packet = Packet.of(moved, turned);
		if (packet != Packet.NONE || last.onGround() != now.onGround() || lastHorizontalCollision != collision)
			packets.add(packet.build(now, collision));

		last = Position.builder()
				.x(moved ? now.x() : last.x())
				.y(moved ? now.y() : last.y())
				.z(moved ? now.z() : last.z())
				.yaw(turned ? now.yaw() : last.yaw())
				.pitch(turned ? now.pitch() : last.pitch())
				.onGround(now.onGround())
				.build();
		if (moved) positionReminder = 0;
		lastHorizontalCollision = collision;
	}

	/**
	 * Remembers the position and rotation a test's move sent outside a tick, as {@code sendPosition} remembers its own.
	 */
	void sent(@NotNull Position position) {
		last = position;
		positionReminder = 0;
	}

	/**
	 * Remembers the rotation a test's look sent outside a tick.
	 */
	void turned(float yaw, float pitch, boolean onGround) {
		last = Position.builder().x(last.x()).y(last.y()).z(last.z()).yaw(yaw).pitch(pitch).onGround(onGround)
				.build();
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

	/**
	 * The movement packet a tick sends, by what changed.
	 */
	private enum Packet {
		NONE {
			@Override
			ServerboundPacket build(@NotNull Position player, boolean collision) {
				return ServerboundMovePlayerStatusOnly.builder()
						.onGround(player.onGround())
						.horizontalCollision(collision)
						.build();
			}
		},
		POSITION {
			@Override
			ServerboundPacket build(@NotNull Position player, boolean collision) {
				return ServerboundMovePlayerPos.builder()
						.position(position(player))
						.onGround(player.onGround())
						.horizontalCollision(collision)
						.build();
			}
		},
		ROTATION {
			@Override
			ServerboundPacket build(@NotNull Position player, boolean collision) {
				return ServerboundMovePlayerRot.builder()
						.yaw(player.yaw())
						.pitch(player.pitch())
						.onGround(player.onGround())
						.horizontalCollision(collision)
						.build();
			}
		},
		BOTH {
			@Override
			ServerboundPacket build(@NotNull Position player, boolean collision) {
				return ServerboundMovePlayerPosRot.builder()
						.position(position(player))
						.yaw(player.yaw())
						.pitch(player.pitch())
						.onGround(player.onGround())
						.horizontalCollision(collision)
						.build();
			}
		};

		private static @NotNull Packet of(boolean moved, boolean turned) {
			if (moved) return turned ? BOTH : POSITION;

			return turned ? ROTATION : NONE;
		}

		private static @NotNull Vec3d position(@NotNull Position player) {
			return new Vec3d(player.x(), player.y(), player.z());
		}

		abstract ServerboundPacket build(@NotNull Position player, boolean collision);
	}
}
