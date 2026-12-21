package me.whereareiam.anvil.edition.java.protocol.worker;

import me.whereareiam.anvil.edition.java.data.packet.JavaPacketData;
import me.whereareiam.anvil.edition.java.data.packet.PacketRegistry;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundFrame;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.type.connection.ConnectionState;
import me.whereareiam.anvil.player.api.channel.Subscription;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The listeners of every packet a player receives as its frame, which names each frame by the player's protocol from
 * Anvil's packet data.
 */
final class FrameListeners {
	private final @Nullable PacketRegistry names;
	private final List<Consumer<? super ClientboundFrame>> listeners = new CopyOnWriteArrayList<>();

	FrameListeners(int protocolNumber) {
		this.names = JavaPacketData.shipped().find(protocolNumber).orElse(null);
	}

	@NotNull Subscription add(@NotNull Consumer<? super ClientboundFrame> listener) {
		listeners.add(listener);

		return () -> listeners.remove(listener);
	}

	boolean wanted() {
		return !listeners.isEmpty();
	}

	/**
	 * Hands a frame to every frame listener. A failing listener is reported on standard error and does not keep the
	 * frame from the others.
	 */
	void handOut(@NotNull ConnectionState state, int id, byte @NotNull [] payload, @Nullable ClientboundPacket packet) {
		if (listeners.isEmpty()) return;

		String name = names == null ? null : names.clientbound(state, id).orElse(null);
		ClientboundFrame frame = new ClientboundFrame(state, id, name, payload, packet);
		for (Consumer<? super ClientboundFrame> listener : listeners) {
			try {
				listener.accept(frame);
			} catch (RuntimeException failure) {
				System.err.println("[Anvil] Warning: a frame listener failed: " + failure);
			}
		}
	}
}
