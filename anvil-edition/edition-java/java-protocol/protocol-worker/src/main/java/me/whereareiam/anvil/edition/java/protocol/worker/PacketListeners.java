package me.whereareiam.anvil.edition.java.protocol.worker;

import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The listeners of one direction's packets, by packet class.
 */
final class PacketListeners {
	private final Map<Class<?>, List<Consumer<JavaPacket>>> listeners = new ConcurrentHashMap<>();

	<P extends JavaPacket> @NotNull Subscription add(@NotNull Class<P> type, @NotNull Consumer<? super P> listener) {
		Consumer<JavaPacket> typed = packet -> listener.accept(type.cast(packet));
		List<Consumer<JavaPacket>> subscribed = listeners.computeIfAbsent(type, ignored -> new CopyOnWriteArrayList<>());
		subscribed.add(typed);

		return () -> subscribed.remove(typed);
	}

	/**
	 * Tells whether a listener of the class exists.
	 */
	boolean listens(@NotNull Class<? extends JavaPacket> type) {
		List<Consumer<JavaPacket>> subscribed = listeners.get(type);
		return subscribed != null && !subscribed.isEmpty();
	}

	/**
	 * Hands a packet to the listeners of its class. A failing listener is reported on standard error and does not keep
	 * the packet from the others.
	 */
	void handOut(@NotNull JavaPacket packet) {
		List<Consumer<JavaPacket>> subscribed = listeners.get(packet.getClass());
		if (subscribed == null) return;

		for (Consumer<JavaPacket> listener : subscribed) {
			try {
				listener.accept(packet);
			} catch (RuntimeException failure) {
				System.err.println("[Anvil] Warning: a listener of " + packet.getClass().getSimpleName() + " failed: "
						+ failure);
			}
		}
	}
}
