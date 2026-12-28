package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import lombok.Getter;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.edition.java.protocol.connection.type.ConnectionState;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.worker.JavaConnection;
import me.whereareiam.anvil.edition.java.protocol.worker.JavaPacketDispatcher;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.PlayerConnectionEvent;
import me.whereareiam.anvil.player.api.model.ViewRotation;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerProfile;
import me.whereareiam.anvil.player.worker.NativeSessionBindings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * One worker player's native sessions: it logs in through the release's client, owns the session generations and their
 * connection bindings, reports each connection's close once, and feeds the player's {@link JavaPacketDispatcher}, which
 * sends on the current session. Callbacks of a replaced session are ignored.
 *
 * @param <S> the native session type of the release's client
 */
final class PlayerSessions<S> implements AutoCloseable {
	private static final int VIEW_DISTANCE = 8;
	/**
	 * How long a closed connection waits for the reason of its closing. Client libraries handle packets on
	 * another thread than connection events, so the close can be reported before the server's disconnect packet.
	 */
	private static final long CLOSE_REASON_GRACE_MILLIS = 300;
	private static final ScheduledExecutorService CLOSE_REPORTS = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "anvil-close-reports");
		thread.setDaemon(true);
		return thread;
	});

	private final @NotNull ClientLogin login;
	private final @NotNull McProtocolClient<S> client;
	private final @NotNull PlayerExtensionChannel channel;
	private final @NotNull NativeSessionBindings<S> nativeBindings;
	/**
	 * The player's Java Edition protocol, which follows the current session.
	 */
	@Getter
	private final @NotNull JavaPacketDispatcher protocol;
	private final AtomicReference<Closing> closing = new AtomicReference<>(Closing.OPEN);
	private volatile @Nullable S session;
	private volatile @NotNull ViewRotation rotation = new ViewRotation(0, 0);

	PlayerSessions(@NotNull WorkerPlayerOptions options, @NotNull McProtocolClient<S> client, @NotNull PlayerExtensionChannel channel) {
		this.login = login(options);
		this.client = client;
		this.channel = channel;
		this.nativeBindings = new NativeSessionBindings<>(client.sessionType(), client::connected);
		this.protocol = new JavaPacketDispatcher(McProtocolClient.LIBRARY_ID, client.protocolNumber(), new SessionConnection());
	}

	synchronized void connect() {
		S current = session;
		if (current != null && client.connected(current)) {
			// A kick is reported from its packet, while the server has yet to close the connection.
			if (closing.get() == Closing.REPORTED) rejoin();
			return;
		}

		closing.set(Closing.OPEN);
		S created = client.open(login, new Listener());
		session = created;
		nativeBindings.attach(created);
		client.connect(created);
	}

	synchronized void disconnect() {
		S current = session;
		if (current == null || !client.connected(current)) return;

		closing.compareAndSet(Closing.OPEN, Closing.DISCONNECTING);
		client.disconnect(current, "Disconnected by Anvil");
	}

	synchronized void rejoin() {
		disconnect();
		session = null;
		connect();
	}

	<T> @NotNull NativeSessions<T> sessions(@NotNull SessionPort<T> port) {
		return nativeBindings.sessions(port);
	}

	synchronized @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
		return nativeBindings.registerConnection(listener);
	}

	/**
	 * Returns the client the player presents to servers.
	 */
	@NotNull PlayerClient client() {
		return login.client();
	}

	@NotNull ViewRotation viewRotation() {
		return rotation;
	}

	void viewRotation(@NotNull ViewRotation rotation) {
		this.rotation = rotation;
	}

	/**
	 * Closes every connection binding and forgets the session.
	 */
	@Override
	public void close() {
		try {
			nativeBindings.close();
		} finally {
			session = null;
		}
	}

	/**
	 * Returns the session the player's packets are sent on.
	 *
	 * @throws IllegalStateException when the player is not connected
	 */
	private @NotNull S connectedSession() {
		S current = session;
		if (current == null || !client.connected(current))
			throw new IllegalStateException("Player '" + login.profile().name() + "' is not connected");

		return current;
	}

	/**
	 * Builds the client login from the resolved options, with the player's language and the worker's other client
	 * settings.
	 */
	private static ClientLogin login(WorkerPlayerOptions options) {
		WorkerProfile profile = options.profile();
		WorkerCredentials credentials = options.credentials();
		WorkerConnection connection = options.connection();

		return ClientLogin.builder()
				.profile(ClientProfile.builder().name(profile.name()).uniqueId(profile.uniqueId()).build())
				.credentials(credentials == null ? null : ClientCredentials.builder()
						.accessToken(credentials.accessToken())
						.sessionServer(credentials.sessionServer())
						.build())
				.minecraftVersion(options.minecraftVersion())
				.client(options.client().toClient())
				.settings(ClientSettings.builder().locale(options.language()).viewDistance(VIEW_DISTANCE).build())
				.connection(ClientConnection.builder()
						.host(connection.host())
						.port(connection.port())
						.virtualHost(connection.virtualHost())
						.sourceAddress(connection.sourceAddress())
						.build())
				.build();
	}

	/**
	 * How far the current connection has closed: Anvil asked it to close, and its close was reported, which happens
	 * once per connection.
	 */
	private enum Closing {
		OPEN,
		DISCONNECTING,
		REPORTED
	}

	/**
	 * Sends the player's packets on its current session through the release's client segment.
	 */
	private final class SessionConnection implements JavaConnection {
		@Override
		public void send(@NotNull ServerboundPacket packet) {
			client.send(connectedSession(), packet);
		}

		@Override
		public boolean supports(@NotNull Class<? extends JavaPacket> type) {
			return client.supports(type);
		}

		@Override
		public boolean handsOverFrames() {
			return true;
		}
	}

	/**
	 * Turns the client's callbacks for the current session generation into player events; callbacks of a
	 * replaced session are ignored.
	 */
	private final class Listener implements ClientListener<S> {
		@Override
		public void granted(@NotNull S current, @NotNull ClientProfile granted) {
			if (current != session) return;
			channel.emit(PlayerConnectionEvent.GRANTED, new PlayerProfile(granted.name(), granted.uniqueId()));
		}

		@Override
		public void loggedIn(@NotNull S current, @NotNull ClientProfile granted) {
			if (current != session) return;
			PlayerProfile profile = new PlayerProfile(granted.name(), granted.uniqueId());
			channel.emit(PlayerConnectionEvent.CHANGED, new PlayerConnectionEvent(true, null, null, profile));
		}

		@Override
		public void teleported(@NotNull S current, float yaw, float pitch) {
			if (current != session) return;
			viewRotation(new ViewRotation(yaw, pitch));
		}

		@Override
		public void disconnected(@NotNull S current, @NotNull DisconnectCause cause, @NotNull String reason) {
			if (current != session) return;
			if (closing.get() == Closing.DISCONNECTING) {
				report(current, DisconnectCause.CLIENT, reason);
				return;
			}
			if (cause != DisconnectCause.CONNECTION_LOST) {
				report(current, cause, reason);
				return;
			}

			// The reason of this close may still be on its way; it wins when it arrives within the grace period.
			CLOSE_REPORTS.schedule(() -> report(current, cause, reason), CLOSE_REASON_GRACE_MILLIS, TimeUnit.MILLISECONDS);
		}

		@Override
		public void received(@NotNull S current, @NotNull ClientboundPacket packet) {
			if (current != session) return;
			protocol.deliver(packet);
		}

		@Override
		public boolean wantsFrames() {
			return protocol.wantsFrames();
		}

		@Override
		public void received(
				@NotNull S current,
				@NotNull ConnectionState state,
				int id,
				byte @NotNull [] payload,
				@Nullable ClientboundPacket packet
		) {
			if (current != session) return;
			protocol.deliver(state, id, payload, packet);
		}

		@Override
		public boolean wants(@NotNull Class<? extends ClientboundPacket> type) {
			return protocol.wants(type);
		}

		private void report(S current, DisconnectCause cause, String reason) {
			if (current != session) return;
			if (closing.getAndSet(Closing.REPORTED) == Closing.REPORTED) return;

			try {
				protocol.disconnected();
				nativeBindings.end(current);
			} finally {
				channel.emit(PlayerConnectionEvent.CHANGED, new PlayerConnectionEvent(false, reason, cause, null));
			}
		}
	}
}
