package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.worker.JavaPacketDispatcher;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.model.ViewRotation;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import me.whereareiam.anvil.player.library.mcprotocol.CleanupFailures;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.worker.NativeSessionBindings;
import me.whereareiam.anvil.player.worker.WorkerProtocols;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * One worker player, which binds the worker's extensions as their {@code PlayerBindingContext}. Native sessions come
 * from the release's client segment and stay opaque here; the player's {@link PlayerSessions} own their generations,
 * the connection events and the view rotation, and its Java Edition protocol, a {@link JavaPacketDispatcher} over the
 * release's client, follows the current session. Adapters come from the worker's verified segments, and a segment's
 * {@link SessionPort} receives the sessions through the kit's {@link NativeSessionBindings}, which checks the port's
 * session type against the client's.
 *
 * @param <S> the native session type of the release's client
 */
final class McProtocolPlayer<S> implements PlayerBindingContext, AutoCloseable {
	private final @NotNull WorkerPlayerOptions options;
	private final @NotNull MinecraftVersion clientVersion;
	private final @NotNull WorkerSegments segments;
	private final @NotNull PlayerExtensionChannel channel;
	private final @NotNull PlayerSessions<S> sessions;
	private final @NotNull WorkerProtocols protocols;

	McProtocolPlayer(
			@NotNull WorkerPlayerOptions options,
			@NotNull McProtocolClient<S> client,
			@NotNull WorkerSegments segments,
			@NotNull PlayerExtensionChannel channel
	) {
		this.options = options;
		this.clientVersion = MinecraftVersion.parse(options.minecraftVersion());
		this.segments = segments;
		this.channel = channel;
		this.sessions = new PlayerSessions<>(options, client, channel);

		JavaPacketDispatcher protocol = sessions.protocol();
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
		return CleanupFailures.undoing(this::close, () -> channel.bind(this, protocols));
	}

	@NotNull JsonNode execute(@NotNull String operation, @NotNull JsonNode arguments) {
		return channel.execute(operation, arguments);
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
		return sessions.client();
	}

	@Override
	public @NotNull String name() {
		return options.profile().name();
	}

	@Override
	public void connect() {
		sessions.connect();
	}

	@Override
	public void disconnect() {
		sessions.disconnect();
	}

	@Override
	public void rejoin() {
		sessions.rejoin();
	}

	@Override
	public <T> @NotNull NativeSessions<T> sessions(@NotNull SessionPort<T> port) {
		return sessions.sessions(port);
	}

	@Override
	public @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
		return sessions.bindConnection(listener);
	}

	@Override
	public <E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		channel.emit(event, payload);
	}

	@Override
	public @NotNull ViewRotation viewRotation() {
		return sessions.viewRotation();
	}

	@Override
	public void viewRotation(@NotNull ViewRotation rotation) {
		sessions.viewRotation(rotation);
	}

	@Override
	public <P> @NotNull P protocol(@NotNull Class<P> type) {
		return protocols.protocol(type);
	}

	@Override
	public <P> @NotNull P adapter(@NotNull Class<P> port) {
		return segments.adapter(port);
	}

	/**
	 * Disconnects the player, then closes its extension bindings before its session bindings.
	 */
	@Override
	public void close() {
		try (sessions; channel) {
			sessions.disconnect();
		}
	}
}
