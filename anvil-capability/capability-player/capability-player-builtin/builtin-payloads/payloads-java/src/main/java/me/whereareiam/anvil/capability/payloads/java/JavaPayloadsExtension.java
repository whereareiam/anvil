package me.whereareiam.anvil.capability.payloads.java;

import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Installs the built-in payloads capability for players that speak the Java Edition protocol: it sends the test's
 * payloads on the channels the player's client claimed, only in the game phase, and emits every payload the server
 * sends on a claimed channel. The player is in the game from the server's login packet until its connection ends or
 * the server returns it to the configuration.
 */
public final class JavaPayloadsExtension implements WorkerExtension {
	private static final String FEATURE = "custom payloads";
	private static final List<Class<? extends JavaPacket>> PACKETS = List.of(
			ClientboundCustomPayload.class,
			ServerboundCustomPayload.class,
			ClientboundLogin.class
	);

	@Override
	public @NotNull String id() {
		return PayloadsChannel.ID;
	}

	/**
	 * Installs the send operation and the payload listeners for one player.
	 *
	 * @throws ProtocolUnavailableException when the player does not speak the Java Edition protocol or its release
	 * carries no custom payloads
	 */
	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		protocol.require(FEATURE, PACKETS);

		ClaimedChannels claimed = new ClaimedChannels(player.name(), player.client());
		AtomicBoolean inGame = new AtomicBoolean();
		operations.register(PayloadsChannel.SEND, payload -> {
			claimed.requireSendable(payload.channel());
			if (!inGame.get())
				throw new IllegalStateException("Player '" + player.name() + "' is not in the game, so it does not send "
						+ "on '" + payload.channel() + "'; it sends payloads from joining the game until it leaves it");

			protocol.send(new ServerboundCustomPayload(payload.channel(), payload.payload()));
			return null;
		});

		List<Subscription> subscriptions = new ArrayList<>();
		subscriptions.add(player.bindConnection(() -> {
			inGame.set(false);
			return () -> inGame.set(false);
		}));
		subscriptions.add(protocol.listen(ClientboundLogin.class, ignored -> inGame.set(true)));
		if (protocol.supports(ClientboundStartConfiguration.class))
			subscriptions.add(protocol.listen(ClientboundStartConfiguration.class, ignored -> inGame.set(false)));
		subscriptions.add(protocol.listen(ClientboundCustomPayload.class, payload -> {
			if (claimed.receives(payload.channel()))
				player.emit(PayloadsChannel.RECEIVED, new ChannelPayload(payload.channel(), payload.payload()));
		}));
		Subscription binding = Subscription.all(subscriptions);

		return binding::close;
	}
}
