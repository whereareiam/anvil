package me.whereareiam.anvil.player.library.mcprotocol.worker.host.event;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * The listeners of one player's events, by event ID. A listener that closes, or whose subscriptions are cleared, hears
 * no later event, even one already on its way.
 */
final class PlayerEventSubscriptions {
	private final Map<String, CopyOnWriteArrayList<Registration>> listeners = new ConcurrentHashMap<>();

	@NotNull Registration add(@NotNull String event, @NotNull Consumer<JsonNode> listener) {
		Registration registration = new Registration(event, listener);
		listeners.computeIfAbsent(event, ignored -> new CopyOnWriteArrayList<>()).add(registration);

		return registration;
	}

	/**
	 * Returns the listeners of an event as they are now.
	 */
	@NotNull List<Registration> recipients(@NotNull String event) {
		var subscribed = listeners.get(event);
		if (subscribed == null) return List.of();

		return List.copyOf(subscribed);
	}

	void clear() {
		listeners.values().forEach(registrations -> registrations.forEach(registration -> registration.active.set(false)));
		listeners.clear();
	}

	/**
	 * One listener of one event.
	 */
	@RequiredArgsConstructor
	final class Registration implements Subscription {
		private final @NotNull String event;
		private final @NotNull Consumer<JsonNode> listener;
		private final AtomicBoolean active = new AtomicBoolean(true);

		boolean active() {
			return active.get();
		}

		void accept(@NotNull JsonNode payload) {
			listener.accept(payload);
		}

		@Override
		public void close() {
			if (!active.compareAndSet(true, false)) return;
			var subscribed = listeners.get(event);
			if (subscribed != null) subscribed.remove(this);
		}
	}
}
