package me.whereareiam.anvil.capability.movement.java.physics.report;

import me.whereareiam.anvil.capability.movement.java.physics.ClientBehaviour;
import me.whereareiam.anvil.capability.movement.java.physics.MovementRules;
import me.whereareiam.anvil.capability.movement.java.physics.player.PlayerBody;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerState;
import me.whereareiam.anvil.capability.movement.model.Position;
import me.whereareiam.anvil.edition.java.physics.entity.placement.EntityPlacement;
import me.whereareiam.anvil.edition.java.protocol.model.world.Vec3d;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPos;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerPosRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerRot;
import me.whereareiam.anvil.edition.java.protocol.packet.player.move.ServerboundMovePlayerStatusOnly;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides the packets the vanilla client sends after each tick of its player and remembers what they told the server,
 * as {@code LocalPlayer.tick} and {@code sendPosition} do: what the {@link InputReporter} tells of the held keys,
 * sprinting and sneaking, then one movement packet: the position when it moved more than {@code 2.0E-4} or every 20
 * ticks, the rotation when it changed, both together, or the ground state (and, from 1.21.2, the horizontal collision)
 * when only that changed. A new player told nothing, so it remembers the origin, as a new {@code LocalPlayer} does. A
 * player that stands where it was placed, without physics, reports only its movement packet, which repeats the
 * position every 20 ticks.
 *
 * <p>Not thread-safe; its owner serializes packets, operations and ticks.</p>
 */
public final class PositionReporter {
	private static final double MOVED = 2.0E-4 * 2.0E-4;

	private final @NotNull MovementRules rules;
	private final @NotNull InputReporter input;
	private @NotNull Position last = Position.builder().build();
	private int positionReminder;
	private boolean lastHorizontalCollision;

	/**
	 * Creates the reporter of a new player that told the server nothing.
	 *
	 * @param rules the client's rules
	 * @param state what the server set of the player, which names its entity
	 * @param inputPackets whether the release carries the held keys, which then also tell sneaking
	 */
	public PositionReporter(@NotNull MovementRules rules, @NotNull PlayerState state, boolean inputPackets) {
		this.rules = rules;
		this.input = new InputReporter(state, inputPackets);
	}

	/**
	 * Returns the packets for the end of a tick, in the order the client sends them, and remembers what they report.
	 *
	 * @param player the simulated player after its tick
	 * @return the packets to send
	 */
	public @NotNull List<ServerboundPacket> report(@NotNull PlayerBody player) {
		List<ServerboundPacket> packets = new ArrayList<>();
		input.report(player, packets);

		EntityPlacement placement = player.placement();
		boolean collision = rules.has(ClientBehaviour.REPORTED_HORIZONTAL_COLLISION)
				&& player.contact().horizontalCollision();
		movement(Position.builder()
				.x(placement.position().x)
				.y(placement.position().y)
				.z(placement.position().z)
				.yaw(placement.yaw())
				.pitch(placement.pitch())
				.onGround(player.contact().onGround())
				.build(), collision, packets);

		return packets;
	}

	/**
	 * Returns the packets for the end of a tick of a player that stands where it was placed, without physics: the
	 * movement packet alone, as a vanilla client whose player does not move sends it, and remembers what it reports.
	 *
	 * @param at where the player stands
	 * @return the packets to send
	 */
	public @NotNull List<ServerboundPacket> standing(@NotNull Position at) {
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
	 *
	 * @param position the position and rotation sent
	 */
	public void sent(@NotNull Position position) {
		last = position;
		positionReminder = 0;
	}

	/**
	 * Remembers the rotation a test's look sent outside a tick.
	 *
	 * @param yaw the yaw sent
	 * @param pitch the pitch sent
	 * @param onGround the ground state sent
	 */
	public void turned(float yaw, float pitch, boolean onGround) {
		last = Position.builder().x(last.x()).y(last.y()).z(last.z()).yaw(yaw).pitch(pitch).onGround(onGround)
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
