package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.library.mcprotocol.worker.channel.WorkerControlChannel;
import me.whereareiam.anvil.player.library.mcprotocol.worker.host.event.PlayerEventDispatcher;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One player's typed channel to its worker player: it creates and destroys the worker player, sends its operations
 * and delivers its events.
 */
final class WorkerPlayerChannel implements ProtocolChannel, AutoCloseable {
	private static final Duration OBSERVATION_INTERVAL = Duration.ofMillis(25);

	private final @NotNull ProtocolWorkerProcess worker;
	private final @NotNull String id;
	private final @NotNull String name;
	private final @NotNull PlayerEventDispatcher events;
	private final WorkerMessageCodec codec = new WorkerMessageCodec();
	private final AtomicBoolean destroyed = new AtomicBoolean();
	private volatile @Nullable WorkerPlayerCapabilities capabilities;

	WorkerPlayerChannel(@NotNull ProtocolWorkerProcess worker, @NotNull String id, @NotNull String name) {
		this.worker = worker;
		this.id = id;
		this.name = name;
		this.events = new PlayerEventDispatcher(name, worker::recordDiagnostic);
	}

	/**
	 * Creates the worker player, which binds the worker's capabilities.
	 *
	 * @return capabilities bound for the player and those unavailable to it
	 */
	@NotNull WorkerPlayerCapabilities create(@NotNull WorkerPlayerOptions options) {
		WorkerPlayerCapabilities created = worker.control(WorkerControlChannel.CREATE_PLAYER, id, options);
		capabilities = created;

		return created;
	}

	void dispatch(@NotNull String eventId, @NotNull JsonNode payload) {
		events.dispatch(eventId, payload);
	}

	boolean destroyed() {
		return destroyed.get();
	}

	/**
	 * Stops admitting events, refuses later requests and destroys the worker player.
	 */
	void destroy() {
		events.stop();
		destroyed.set(true);
		worker.control(WorkerControlChannel.DESTROY_PLAYER, id, null);
	}

	/**
	 * Tells the player's listeners of its destruction and forgets them.
	 */
	@Override
	public void close() {
		events.close();
	}

	@Override
	public <Q, R> @Nullable R request(@NotNull OperationDescriptor<Q, R> operation, @Nullable Q request) {
		if (request == null && operation.requestType() != Void.class)
			throw new IllegalArgumentException("Operation '" + operation.id() + "' requires a "
					+ operation.requestType().getName() + " request");

		ensureOpen();
		JsonNode result = worker.request(operation.id(), id, arguments -> arguments.setAll(codec.request(operation, request)));

		return codec.open(result, operation.responseType());
	}

	@Override
	public <E> @NotNull Subscription subscribe(@NotNull EventDescriptor<E> event, @NotNull Consumer<E> listener) {
		ensureOpen();
		return events.subscribe(event.id(), payload -> listener.accept(codec.open(payload, event.payloadType())));
	}

	@Override
	public void await(
			@NotNull BooleanSupplier condition,
			@NotNull String description,
			@NotNull Duration timeout
	) {
		if (timeout.isNegative() || timeout.isZero()) throw new IllegalArgumentException("timeout must be positive");

		long deadline = System.nanoTime() + timeout.toNanos();
		while (System.nanoTime() < deadline) {
			events.throwIfFailed();
			if (condition.getAsBoolean()) return;

			try {
				Thread.sleep(OBSERVATION_INTERVAL);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("Interrupted while waiting for player '" + name + "'", exception);
			}
		}

		throw new IllegalStateException("Player '" + name + "' did not " + description + " within " + timeout
				+ "; events=" + events.history() + worker.diagnosticTail());
	}

	/**
	 * Returns the capabilities bound for this player when it was created.
	 *
	 * @return immutable capability IDs
	 */
	@Override
	public @NotNull Set<String> installedCapabilities() {
		return Set.copyOf(created().capabilities());
	}

	/**
	 * Returns the capabilities this player's worker could not install, including those whose binding
	 * failed to link while creating this player.
	 *
	 * @return immutable reasons keyed by capability ID
	 */
	@Override
	public @NotNull Map<String, String> unavailableCapabilities() {
		Map<String, String> reasons = new LinkedHashMap<>(worker.unavailableCapabilities());
		reasons.putAll(created().unavailable());
		return Map.copyOf(reasons);
	}

	private WorkerPlayerCapabilities created() {
		WorkerPlayerCapabilities created = capabilities;
		if (created == null) throw new IllegalStateException("Player '" + name + "' is not created on its worker");

		return created;
	}

	private void ensureOpen() {
		if (destroyed.get()) throw new IllegalStateException("Simulated player '" + name + "' has been destroyed");
		events.throwIfFailed();
	}
}
