package me.whereareiam.anvil.player.library.mcprotocol.worker.host.event;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.player.PlayerConnectionEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.host.event.PlayerEventSubscriptions.Registration;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * Delivers ordered player events outside the shared RPC reader and contains subscription failures. Events queue
 * without a limit on their number, because the server sends packets in bursts, which a tap of every packet turns into
 * as many events; a player fails when its callbacks make no progress, which bounds what waits by the time a stuck
 * callback is allowed.
 */
public final class PlayerEventDispatcher implements AutoCloseable {
	private static final Duration STALL_LIMIT = Duration.ofSeconds(10);
	private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(5);

	private final @NotNull String player;
	private final @NotNull CallbackQueue callbacks;
	private final @NotNull PlayerEventLog log;
	private final PlayerEventSubscriptions subscriptions = new PlayerEventSubscriptions();
	private boolean stopping;
	private volatile boolean cancelNormalCallbacks;
	private boolean closed;

	/**
	 * Creates the dispatcher of one player.
	 *
	 * @param player the player's name
	 * @param diagnostics receives the player's event failures
	 */
	public PlayerEventDispatcher(@NotNull String player, @NotNull Consumer<String> diagnostics) {
		this(player, diagnostics, STALL_LIMIT);
	}

	/**
	 * Creates the dispatcher of one player.
	 *
	 * @param stallLimit how long events may wait while no callback finishes before the player fails
	 */
	PlayerEventDispatcher(@NotNull String player, @NotNull Consumer<String> diagnostics, @NotNull Duration stallLimit) {
		this.player = player;
		this.callbacks = new CallbackQueue(player, stallLimit);
		this.log = new PlayerEventLog(diagnostics);
	}

	/**
	 * Subscribes to one event of the player.
	 *
	 * @param event event ID on the worker channel
	 * @param listener receives each payload on the player's event thread
	 * @return the subscription, which stops the listener when closed
	 * @throws IllegalStateException when the player's events are closing or failed
	 */
	public synchronized @NotNull Subscription subscribe(@NotNull String event, @NotNull Consumer<JsonNode> listener) {
		if (stopping) throw new IllegalStateException("Player '" + player + "' event channel is closing");
		throwIfFailed();

		return subscriptions.add(event, listener);
	}

	/**
	 * Queues an event for its listeners, unless the player's events are stopping. The player fails instead when its
	 * callbacks finished nothing within the stall limit while events waited.
	 *
	 * @param event event ID on the worker channel
	 * @param payload the event's payload
	 */
	public synchronized void dispatch(@NotNull String event, @NotNull JsonNode payload) {
		if (stopping) return;
		log.remember(event + " " + payload);
		List<Registration> recipients = subscriptions.recipients(event);
		if (recipients.isEmpty()) return;

		int waiting = callbacks.stalled();
		if (waiting > 0) {
			stopping = true;
			log.fail("Player '" + player + "' event callbacks finished nothing within " + callbacks.stallLimit() + " while "
					+ waiting + " capability events waited", new IllegalStateException("Event callbacks stalled"));
			callbacks.shutdownNow();
			return;
		}

		callbacks.submit(() -> deliver(event, payload, recipients));
	}

	/**
	 * Throws a new exception for the recorded failure, so that every caller, such as a wait and the cleanup after it,
	 * reports it from its own stack and none suppresses the exception another already threw.
	 *
	 * @throws IllegalStateException when the player's events failed
	 */
	public void throwIfFailed() {
		log.throwIfFailed();
	}

	/**
	 * Returns the player's latest events and failures.
	 *
	 * @return the events, oldest first
	 */
	public @NotNull String history() {
		return log.history();
	}

	/**
	 * Stops normal event admission before the child player is destroyed. Accepted callbacks drain
	 * while their RPCs are still valid; destruction from a callback cancels later normal events.
	 */
	public void stop() {
		synchronized (this) {
			stopping = true;
			if (callbacks.onDispatchThread()) {
				cancelNormalCallbacks = true;
				callbacks.clear();
				return;
			}
			callbacks.shutdown();
		}
		try {
			if (!callbacks.awaitTermination(CLOSE_TIMEOUT)) {
				callbacks.shutdownNow();
				subscriptions.clear();
				log.fail("Player '" + player + "' event callbacks did not finish within " + CLOSE_TIMEOUT,
						new IllegalStateException("Event callback shutdown timed out"));
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			callbacks.shutdownNow();
			subscriptions.clear();
			log.fail("Interrupted while closing event callbacks for player '" + player + "'", interrupted);
		}
	}

	/**
	 * Stops the player's events, tells the listeners of its destruction and forgets every listener.
	 *
	 * @throws IllegalStateException when the player's events failed
	 */
	@Override
	public void close() {
		synchronized (this) {
			if (closed) return;
			closed = true;
		}
		stop();
		Runnable notifyDestroyed = () -> {
			String event = PlayerConnectionEvent.DESTROYED.id();
			try { deliver(event, WorkerMessageCodec.emptyEnvelope(), subscriptions.recipients(event)); }
			finally { subscriptions.clear(); }
		};
		if (callbacks.onDispatchThread() && !callbacks.isShutdown()) {
			callbacks.finish(notifyDestroyed);
			return;
		}
		notifyDestroyed.run();
		throwIfFailed();
	}

	private void deliver(String event, JsonNode payload, List<Registration> recipients) {
		for (Registration registration : recipients) {
			if (cancelNormalCallbacks && !event.equals(PlayerConnectionEvent.DESTROYED.id())) return;
			if (!registration.active()) continue;
			try {
				registration.accept(payload);
			} catch (RuntimeException | Error cause) {
				registration.close();
				log.fail("Capability event '" + event + "' failed for player '" + player + "'", cause);
			}
		}
	}
}
