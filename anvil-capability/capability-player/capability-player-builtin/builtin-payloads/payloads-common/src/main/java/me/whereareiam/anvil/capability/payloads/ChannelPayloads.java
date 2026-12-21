package me.whereareiam.anvil.capability.payloads;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.model.player.Expectation;
import me.whereareiam.anvil.capability.api.history.HistoryCursor;
import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Payloads capability driven over a player's typed channel: the worker's payloads extension sends what the test asks
 * for on the channels the player claimed and reports every payload the server sends on them, which this side keeps.
 * The channel releases the event subscription together with the player.
 */
final class ChannelPayloads implements Payloads {
	private final ProtocolChannel playerChannel;
	private final CopyOnWriteArrayList<ChannelPayload> received = new CopyOnWriteArrayList<>();

	ChannelPayloads(@NotNull ProtocolChannel playerChannel) {
		this.playerChannel = playerChannel;
		playerChannel.subscribe(PayloadsChannel.RECEIVED, received::add);
	}

	@Override
	public void send(@NotNull Key channel, byte @NotNull [] payload) {
		if (payload.length > MAX_PAYLOAD)
			throw new IllegalArgumentException("A payload on '" + channel + "' of " + payload.length
					+ " bytes is larger than the " + MAX_PAYLOAD + " bytes a server accepts from a client");

		playerChannel.request(PayloadsChannel.SEND, new ChannelPayload(channel, payload.clone()));
	}

	@Override
	public @NotNull List<ChannelPayload> received() {
		return List.copyOf(received);
	}

	@Override
	public @NotNull PayloadWatch watch() {
		return new Watch(new HistoryCursor<>(this::received));
	}

	/**
	 * A watch over this player's received payloads, which waits through the player's channel.
	 */
	@RequiredArgsConstructor
	private final class Watch implements PayloadWatch {
		private final @NotNull HistoryCursor<ChannelPayload> cursor;

		@Override
		public @NotNull ChannelPayload received(@NotNull Key channel, @NotNull Duration timeout) {
			Predicate<ChannelPayload> payload = on(channel);
			playerChannel.await(() -> cursor.find(payload) != null, describe(channel), timeout);
			return Objects.requireNonNull(cursor.take(payload));
		}

		@Override
		public void neverReceived(@NotNull Key channel, @NotNull Duration duration) {
			Predicate<ChannelPayload> payload = on(channel);
			try {
				playerChannel.await(() -> cursor.find(payload) != null, describe(channel), duration);
			} catch (IllegalStateException quiet) {
				if (cursor.find(payload) == null) return;
			}

			throw new IllegalStateException("Server sent the player a payload on '" + channel
					+ "', which it must not send");
		}

		@Override
		public @NotNull Expectation expectReceived(@NotNull Key channel) {
			Predicate<ChannelPayload> payload = on(channel);
			return Expectation.of(describe(channel), () -> cursor.find(payload) != null);
		}

		@Override
		public @NotNull List<ChannelPayload> unread() {
			return cursor.unread();
		}

		private static Predicate<ChannelPayload> on(Key channel) {
			return payload -> payload.channel().equals(channel);
		}

		private static String describe(Key channel) {
			return "receive a payload on '" + channel + "'";
		}
	}
}
