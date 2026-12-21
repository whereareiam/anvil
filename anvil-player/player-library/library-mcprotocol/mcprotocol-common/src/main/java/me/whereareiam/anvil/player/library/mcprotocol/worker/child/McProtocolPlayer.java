package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.api.model.player.PlayerClient;
import me.whereareiam.anvil.api.model.player.PlayerProfile;
import me.whereareiam.anvil.api.type.DisconnectCause;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.type.connection.ConnectionState;
import me.whereareiam.anvil.edition.java.protocol.worker.JavaConnection;
import me.whereareiam.anvil.edition.java.protocol.worker.JavaPacketDispatcher;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.player.PlayerConnectionEvent;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientConnection;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientSettings;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerProfile;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.NativeSessionBindings;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import me.whereareiam.anvil.player.worker.WorkerOperation;
import me.whereareiam.anvil.player.worker.WorkerProtocols;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * One worker player, which binds the worker's extensions as their {@code PlayerBindingContext}. Native sessions come
 * from the release's client segment and stay opaque here; this player owns their generations, the connection
 * events and the view rotation, and its Java Edition protocol, a {@link JavaPacketDispatcher} over the release's
 * client, follows the current session. Adapters come from the worker's verified segments, and a segment's
 * {@link SessionPort} receives the sessions through the kit's {@link NativeSessionBindings}, which checks the port's
 * session type against the client's.
 *
 * @param <S> the native session type of the release's client
 */
final class McProtocolPlayer<S> implements PlayerBindingContext, AutoCloseable {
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

	private final String id;
	private final @NotNull WorkerPlayerOptions options;
	private final @NotNull MinecraftVersion clientVersion;
	private final @NotNull PlayerClient presented;
	private final McProtocolClient<S> client;
	private final WorkerSegments segments;
	private final WorkerMessageWriter events;
	private final WorkerExtensions capabilities;
	private final JavaPacketDispatcher protocol;
	private final WorkerProtocols protocols;

	private final @NotNull WorkerMessageCodec codec = new WorkerMessageCodec();
	private final AtomicBoolean disconnectNotified = new AtomicBoolean();
	private volatile boolean disconnecting;
	private final NativeSessionBindings<S> nativeBindings;

	private WorkerExtensions.PlayerBindings bindings;
	private volatile @Nullable S session;
	private volatile @NotNull ViewRotation rotation = new ViewRotation(0, 0);

	McProtocolPlayer(
			String id,
			@NotNull WorkerPlayerOptions options,
			McProtocolClient<S> client,
			WorkerSegments segments,
			WorkerMessageWriter events,
			WorkerExtensions capabilities
	) {
		this.id = id;
		this.options = options;
		this.clientVersion = MinecraftVersion.parse(options.minecraftVersion());
		this.presented = options.client().toClient();

		this.client = client;
		this.segments = segments;
		this.events = events;

		this.capabilities = capabilities;
		this.nativeBindings = new NativeSessionBindings<>(client.sessionType(), client::connected);
		this.protocol = new JavaPacketDispatcher(McProtocolClient.LIBRARY_ID, client.protocolNumber(),
				new SessionConnection());
		this.protocols = WorkerProtocols.builder(McProtocolClient.LIBRARY_ID)
				.speak(JavaProtocol.class, protocol, protocol::scoped)
				.build();
	}

	/**
	 * Binds the worker's capabilities to this player.
	 *
	 * @return capabilities bound for this player and those unavailable to it
	 */
	@NotNull WorkerPlayerCapabilities initialize() {
		try {
			bindings = capabilities.bind(this, protocols);
			return WorkerPlayerCapabilities.builder()
					.capabilities(capabilities.capabilities())
					.unavailable(capabilities.unavailable())
					.build();
		} catch (RuntimeException | Error failure) {
			try {
				close();
			} catch (RuntimeException | Error cleanup) {
				if (failure != cleanup) failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}

	@NotNull JsonNode execute(@NotNull String operation, @NotNull JsonNode arguments) {
		return execute(bindings.operation(operation), arguments);
	}

	private <Q, R> JsonNode execute(WorkerOperation<Q, R> operation, JsonNode arguments) {
		return codec.handler(operation.descriptor(), operation::apply).apply(arguments);
	}

	@Override
	public @NotNull UUID uniqueId() {
		return options.profile().uniqueId();
	}

	@Override
	public @NotNull MinecraftVersion clientVersion() {
		return clientVersion;
	}

	@Override
	public @NotNull PlayerClient client() {
		return presented;
	}

	@Override
	public @NotNull String name() {
		return options.profile().name();
	}

	@Override
	public synchronized void connect() {
		S current = session;
		if (current != null && client.connected(current)) return;

		disconnectNotified.set(false);
		disconnecting = false;
		S created = client.open(login(), new Listener());
		session = created;
		nativeBindings.attach(created);
		client.connect(created);
	}

	/**
	 * Builds the client login from the resolved options, with the player's language and the worker's other client
	 * settings.
	 */
	private ClientLogin login() {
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
				.client(presented)
				.settings(ClientSettings.builder().locale(options.language()).viewDistance(VIEW_DISTANCE).build())
				.connection(ClientConnection.builder()
						.host(connection.host())
						.port(connection.port())
						.virtualHost(connection.virtualHost())
						.sourceAddress(connection.sourceAddress())
						.build())
				.build();
	}

	@Override
	public synchronized void disconnect() {
		S current = session;
		if (current != null && client.connected(current)) {
			disconnecting = true;
			client.disconnect(current, "Disconnected by Anvil");
		}
	}

	@Override
	public synchronized void rejoin() {
		disconnect();
		session = null;
		connect();
	}

	@Override
	public <T> @NotNull NativeSessions<T> sessions(@NotNull SessionPort<T> port) {
		return nativeBindings.sessions(port);
	}

	/**
	 * Returns the session the player's packets are sent on.
	 *
	 * @throws IllegalStateException when the player is not connected
	 */
	private @NotNull S connectedSession() {
		S current = session;
		if (current == null || !client.connected(current))
			throw new IllegalStateException("Player '" + options.profile().name() + "' is not connected");

		return current;
	}

	@Override
	public synchronized @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
		return nativeBindings.registerConnection(listener);
	}

	@Override
	public <E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		events.event(id, event.id(), codec.event(event, payload));
	}

	@Override
	public @NotNull ViewRotation viewRotation() {
		return rotation;
	}

	@Override
	public void viewRotation(@NotNull ViewRotation rotation) {
		this.rotation = rotation;
	}

	@Override
	public <P> @NotNull P protocol(@NotNull Class<P> type) {
		return protocols.protocol(type);
	}

	@Override
	public <P> @NotNull P adapter(@NotNull Class<P> port) {
		return segments.adapter(port);
	}

	@Override
	public void close() {
		try (nativeBindings; var ignored = bindings) {
			disconnect();
		} finally {
			session = null;
		}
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
			emit(PlayerConnectionEvent.GRANTED, new PlayerProfile(granted.name(), granted.uniqueId()));
		}

		@Override
		public void loggedIn(@NotNull S current, @NotNull ClientProfile granted) {
			if (current != session) return;
			PlayerProfile profile = new PlayerProfile(granted.name(), granted.uniqueId());
			emit(PlayerConnectionEvent.CHANGED, new PlayerConnectionEvent(true, null, null, profile));
		}

		@Override
		public void teleported(@NotNull S current, float yaw, float pitch) {
			if (current != session) return;
			viewRotation(new ViewRotation(yaw, pitch));
		}

		@Override
		public void disconnected(@NotNull S current, @NotNull DisconnectCause cause, @NotNull String reason) {
			if (current != session) return;
			if (disconnecting) {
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
			if (!disconnectNotified.compareAndSet(false, true)) return;

			try {
				protocol.disconnected();
				nativeBindings.end(current);
			} finally {
				emit(PlayerConnectionEvent.CHANGED, new PlayerConnectionEvent(false, reason, cause, null));
			}
		}
	}
}
