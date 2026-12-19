package me.whereareiam.anvil.capability.overlays.java;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.overlays.channel.OverlaysChannel;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundBossEvent;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundClearTitles;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetActionBarText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetSubtitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.packet.overlay.ClientboundSetTitlesAnimation;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * Installs the built-in overlays capability for players that speak the Java Edition protocol: it emits each title the
 * player's current connection shows, through {@link ClientTitles}, each action bar it receives, whether through the
 * action-bar packet or as a system message shown as an overlay, and each change of its boss bars, through
 * {@link ClientBossBars}. Each connection starts without a title and without boss bars, and the
 * bars still shown when it ends are emitted as removed. The overlays extension registers no operations.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class JavaOverlaysExtension implements WorkerExtension<NoNativeSession> {
	@NotNull
	private final LongSupplier nanoClock;

	/**
	 * Creates the extension, timing titles on the system clock.
	 */
	public JavaOverlaysExtension() {
		this(System::nanoTime);
	}

	@Override
	public @NotNull String id() {
		return OverlaysChannel.ID;
	}

	@Override
	public @NotNull Class<NoNativeSession> nativeSessionType() {
		return NoNativeSession.class;
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext<NoNativeSession> player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		AtomicReference<ClientTitles> titles = new AtomicReference<>(new ClientTitles(player, nanoClock));
		ClientBossBars bossBars = new ClientBossBars(player);

		Subscription connections = player.bindConnection(() -> {
			titles.set(new ClientTitles(player, nanoClock));
			return bossBars::removeAll;
		});
		Subscription binding = Subscription.all(
				protocol.listen(ClientboundSetTitleText.class, packet -> titles.get().title(packet)),
				protocol.listen(ClientboundSetSubtitleText.class, packet -> titles.get().subtitle(packet)),
				protocol.listen(ClientboundSetTitlesAnimation.class, packet -> titles.get().times(packet)),
				protocol.listen(ClientboundClearTitles.class, packet -> titles.get().cleared(packet)),
				protocol.listen(ClientboundSetActionBarText.class, packet ->
						player.emit(OverlaysChannel.ACTION_BAR, packet.text())),
				protocol.listen(ClientboundSystemChat.class, packet -> {
					if (packet.overlay()) player.emit(OverlaysChannel.ACTION_BAR, packet.text().plain());
				}),
				protocol.listen(ClientboundBossEvent.class, bossBars::apply),
				bossBars::discard,
				connections
		);

		return binding::close;
	}
}
