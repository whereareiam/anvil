package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.CleanupFailures;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.model.AuthenticationSession;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Library-owned player handle backed by an isolated worker, whose typed player channel is its
 * {@link WorkerPlayerChannel}.
 */
final class RemoteProtocolPlayer implements ProtocolPlayer {
	private static final String OFFLINE_UUID_PREFIX = "OfflinePlayer:";

	private final @NotNull ProtocolWorkerProcess worker;
	private final @NotNull PlayerRequest request;
	private final @NotNull PlayerProfile requested;
	private final String id = UUID.randomUUID().toString();
	private final AtomicBoolean destroying = new AtomicBoolean();
	private final GrantedProfiles granted = new GrantedProfiles();
	private final @NotNull WorkerPlayerChannel channel;

	RemoteProtocolPlayer(
			@NotNull ProtocolWorkerProcess worker,
			@NotNull PlayerRequest request,
			@Nullable AuthenticationSession authentication
	) {
		this.worker = worker;
		this.request = request;
		this.channel = new WorkerPlayerChannel(worker, id, request.name());
		this.requested = authentication == null
				? new PlayerProfile(request.username(),
						UUID.nameUUIDFromBytes((OFFLINE_UUID_PREFIX + request.username()).getBytes(StandardCharsets.UTF_8)))
				: new PlayerProfile(authentication.username(), authentication.uuid());

		worker.register(id, this);
		CleanupFailures.undoing(() -> {
			worker.unregister(id);
			channel.close();
		}, () -> channel.create(options(authentication)));
	}

	private WorkerPlayerOptions options(@Nullable AuthenticationSession authentication) {
		GameConnection connection = request.connection();
		return WorkerPlayerOptions.builder()
				.profile(WorkerProfile.builder()
						.name(requested.username())
						.uniqueId(requested.uniqueId())
						.build())
				.credentials(authentication == null ? null : WorkerCredentials.builder()
						.accessToken(authentication.accessToken())
						.sessionServer(authentication.sessionServer())
						.build())
				.minecraftVersion(request.clientVersion().toString())
				.language(request.language())
				.client(WorkerClient.of(request.client()))
				.connection(WorkerConnection.builder()
						.host(connection.workerTarget().getHostString())
						.port(connection.workerTarget().getPort())
						.virtualHost(connection.announcedHost())
						.sourceAddress(connection.sourceAddress() == null ? null : connection.sourceAddress().getHostAddress())
						.build())
				.build();
	}

	/**
	 * Records the profile a login grants before subscribers see the event, so that the granted profile read after the
	 * session reports its connection is already the new one.
	 */
	void event(@NotNull String eventId, @NotNull JsonNode payload) {
		granted.record(eventId, payload);
		channel.dispatch(eventId, payload);
	}

	@Override
	public @NotNull String name() {
		return request.name();
	}

	@Override
	public @NotNull MinecraftVersion clientVersion() {
		return request.clientVersion();
	}

	@Override
	public @NotNull String libraryId() {
		return McProtocolClient.LIBRARY_ID;
	}

	@Override
	public @NotNull ProtocolRelease release() {
		return worker.release();
	}

	@Override
	public @NotNull PlayerProfile requestedProfile() {
		return requested;
	}

	@Override
	public @Nullable PlayerProfile grantedProfile() {
		return granted.current();
	}

	@Override
	public @NotNull List<PlayerProfile> grantedProfiles() {
		return granted.all();
	}

	@Override
	public @NotNull <T> Optional<T> findService(@NotNull Class<T> type) {
		return Optional.empty();
	}

	@Override
	public boolean destroyed() {
		return channel.destroyed();
	}

	@Override
	public void destroy() {
		if (!destroying.compareAndSet(false, true)) return;

		try (channel) {
			channel.destroy();
		} finally {
			worker.unregister(id);
		}
	}

	@Override
	public @NotNull Optional<ProtocolChannel> channel() { return Optional.of(channel); }
}
