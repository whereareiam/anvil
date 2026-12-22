package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.PlayerBindings;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import me.whereareiam.anvil.player.worker.WorkerOperation;
import me.whereareiam.anvil.player.worker.WorkerProtocols;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One worker player's side of its channel to the host: the worker extensions bound to the player, the operations they
 * registered, which the host calls, and the events they emit, which the host receives.
 */
@RequiredArgsConstructor
final class PlayerExtensionChannel implements AutoCloseable {
	private final @NotNull String id;
	private final @NotNull WorkerMessageWriter events;
	private final @NotNull WorkerExtensions capabilities;
	private final @NotNull WorkerMessageCodec codec = new WorkerMessageCodec();
	private @Nullable PlayerBindings bindings;

	/**
	 * Binds the worker's capabilities to the player.
	 *
	 * @return capabilities bound for this player and those unavailable to it
	 */
	@NotNull WorkerPlayerCapabilities bind(@NotNull PlayerBindingContext player, @NotNull WorkerProtocols protocols) {
		bindings = capabilities.bind(player, protocols);
		return WorkerPlayerCapabilities.builder()
				.capabilities(capabilities.capabilities())
				.unavailable(capabilities.unavailable())
				.build();
	}

	@NotNull JsonNode execute(@NotNull String operation, @NotNull JsonNode arguments) {
		if (bindings == null) throw new IllegalStateException("Player '" + id + "' has no capabilities bound");

		return execute(bindings.operation(operation), arguments);
	}

	<E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		events.event(id, event.id(), codec.event(event, payload));
	}

	/**
	 * Closes the player's bindings, in reverse order.
	 */
	@Override
	public void close() {
		if (bindings != null) bindings.close();
	}

	private <Q, R> JsonNode execute(WorkerOperation<Q, R> operation, JsonNode arguments) {
		return codec.handler(operation.descriptor(), operation::apply).apply(arguments);
	}
}
