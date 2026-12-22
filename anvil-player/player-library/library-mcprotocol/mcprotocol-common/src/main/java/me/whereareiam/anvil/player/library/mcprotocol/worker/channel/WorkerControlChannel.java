package me.whereareiam.anvil.player.library.mcprotocol.worker.channel;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;

/**
 * The lifecycle operations the host sends a worker, with the values each carries: the contract both ends of the
 * worker channel share for its {@link WorkerControlOperation}s. Unlike a player's operations, a control operation
 * carries its value without an envelope, and an operation without a value carries an empty object.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkerControlChannel {
	/**
	 * Creates a player from its options and answers the capabilities its worker installed.
	 */
	public static final OperationDescriptor<WorkerPlayerOptions, WorkerPlayerCapabilities> CREATE_PLAYER =
			new OperationDescriptor<>(WorkerControlOperation.CREATE_PLAYER.wireName(), WorkerPlayerOptions.class,
					WorkerPlayerCapabilities.class);
	/**
	 * Closes a player and forgets it.
	 */
	public static final OperationDescriptor<Void, Void> DESTROY_PLAYER =
			new OperationDescriptor<>(WorkerControlOperation.DESTROY_PLAYER.wireName(), Void.class, Void.class);
	/**
	 * Stops the worker after its answer.
	 */
	public static final OperationDescriptor<Void, Void> SHUTDOWN =
			new OperationDescriptor<>(WorkerControlOperation.SHUTDOWN.wireName(), Void.class, Void.class);
}
