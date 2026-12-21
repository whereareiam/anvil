package me.whereareiam.anvil.capability.movement.java.physics;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import me.whereareiam.anvil.capability.movement.java.physics.server.PlayerStatePackets;
import me.whereareiam.anvil.capability.movement.model.MovementInput;
import me.whereareiam.anvil.edition.java.data.block.JavaBlockData;
import me.whereareiam.anvil.edition.java.data.block.exception.BlockDataUnavailableException;
import me.whereareiam.anvil.edition.java.physics.world.BlockReader;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.JavaWorld;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundClientTickEnd;
import me.whereareiam.anvil.edition.java.protocol.packet.player.ServerboundPlayerAbilities;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Whether the player's client runs physics, and its tick in a level: with physics on, the client simulates its player
 * from where it was placed, with the keys a test holds, and counts the ticks it simulated; without, the player stands
 * where it was placed and still sends what a standing vanilla client sends. Physics runs on the blocks the client knows,
 * read by the block data of its protocol, and a tick that throws turns it off with the reason.
 *
 * <p>Not thread-safe; its owner serializes packets, operations and ticks.</p>
 */
final class ClientPhysics {
	private final @NotNull String name;
	private final @NotNull JavaProtocol protocol;
	private final @NotNull JavaWorld world;
	private final @NotNull ClientPosition position;
	/**
	 * The blocks the client knows while physics runs, or {@code null} while it is off.
	 */
	@Getter(AccessLevel.PACKAGE)
	private @Nullable BlockReader blocks;
	/**
	 * Why physics last turned off after a failure, or {@code null}.
	 */
	@Getter(AccessLevel.PACKAGE)
	private @Nullable String failure;
	/**
	 * How many ticks the client simulated.
	 */
	@Getter(AccessLevel.PACKAGE)
	private long ticks;
	/**
	 * The keys the next ticks simulate.
	 */
	@Setter(AccessLevel.PACKAGE)
	private @NotNull MovementInput input = MovementInput.NONE;

	ClientPhysics(@NotNull String name, @NotNull JavaProtocol protocol, @NotNull ClientPosition position) {
		this.name = name;
		this.protocol = protocol;
		this.world = protocol.world();
		this.position = position;
	}

	/**
	 * Tells whether physics runs.
	 */
	boolean on() {
		return blocks != null;
	}

	/**
	 * Turns physics on, where the player's release can run it.
	 *
	 * @return why physics cannot run for the player's release, or {@code null} when it runs
	 */
	@Nullable String turnOn() {
		try {
			protocol.require("what client physics follows", PlayerStatePackets.PACKETS);
			protocol.require("the flight client physics toggles", List.of(ServerboundPlayerAbilities.class));
			if (blocks == null) blocks = new BlockReader(world, JavaBlockData.shipped().require(protocol.protocolNumber()));
			failure = null;
			return null;
		} catch (ProtocolUnavailableException | BlockDataUnavailableException exception) {
			return exception.getMessage();
		}
	}

	/**
	 * Turns physics off; the client stays where the simulated player was.
	 *
	 * @param reason why a failure turned it off, or {@code null} when a test did
	 */
	void turnOff(@Nullable String reason) {
		position.stop();
		blocks = null;
		failure = reason;
	}

	/**
	 * Stops physics for good as the movement closes, leaving the client where the simulated player is.
	 */
	void halt() {
		blocks = null;
	}

	/**
	 * Runs the player's own tick in a level where it is in a loaded chunk, simulated with physics on and standing where it
	 * was placed without, with the packets it reports unless it is dead, then the end of the client tick where the
	 * release carries it. A physics tick that throws turns physics off with the reason, and the player stands from then
	 * on.
	 */
	void tick() {
		if (world.level().isEmpty()) return;

		if (blocks != null) simulate(blocks);
		else position.stand(world, protocol::send);
		if (protocol.supports(ServerboundClientTickEnd.class)) protocol.send(new ServerboundClientTickEnd());
	}

	/**
	 * Turns physics off after the client's loop stopped ticking on a failure.
	 */
	void stopped(@NotNull Throwable cause) {
		turnOff(cause.toString());
		System.err.println("The client of player '" + name + "' stopped ticking after a tick failed: " + cause);
	}

	private void simulate(@NotNull BlockReader reader) {
		try {
			if (position.tick(reader, world, input, protocol::send)) ticks++;
		} catch (RuntimeException cause) {
			turnOff(cause.toString());
			System.err.println("Client physics of player '" + name + "' turned off after a tick failed: " + cause);
		}
	}
}
