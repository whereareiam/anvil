package external.fixture.protocol;

import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryProvider;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Deterministic in-process transport fixture. It tests extension contracts, not Minecraft packets.
 * Its single release verifies Minecraft 1.21.11, so it ties with any other library verifying that
 * version unless a declaration selects one.
 *
 * <p>What happened to its libraries is kept in the engine's JVM, because the cache a library is given belongs to the
 * workbench, which can be another machine.</p>
 */
public class FixtureLibraryProvider implements ProtocolLibraryProvider {
	private static final List<String> LIFECYCLE = new CopyOnWriteArrayList<>();

	/**
	 * Returns what happened to the libraries of this fixture since its extension was loaded.
	 *
	 * @return {@code created} and {@code closed}, in order
	 */
	public static @NotNull List<String> lifecycle() {
		return List.copyOf(LIFECYCLE);
	}

	@Override
	public @NotNull String id() {
		return "fixture";
	}

	@Override
	public @NotNull List<ProtocolRelease> releases(@NotNull ProtocolLibraryContext context) {
		MinecraftVersion version = MinecraftVersion.parse("1.21.11");
		return List.of(ProtocolRelease.builder().libraryVersion("fixture").minecraftVersion(version)
				.verifiedVersion(version).protocolNumber(774).javaVersion(21).build());
	}

	@Override
	public @NotNull ProtocolLibrary create(@NotNull ProtocolLibraryContext context, @NotNull ProtocolWorkerLauncher workers) {
		LIFECYCLE.add("created");
		List<ProtocolRelease> releases = releases(context);
		return new ProtocolLibrary() {
			@Override
			public @NotNull String id() {
				return FixtureLibraryProvider.this.id();
			}

			@Override
			public @NotNull List<ProtocolRelease> releases() {
				return releases;
			}

			@Override
			public @NotNull ProtocolPlayer create(@NotNull PlayerRequest request) {
				ProtocolRelease release = releases.stream()
						.filter(candidate -> candidate.minecraftVersions().contains(request.clientVersion()))
						.findFirst()
						.orElseThrow(() -> new IllegalArgumentException("No fixture release speaks Minecraft " + request.clientVersion()));
				return player(request, release);
			}

			@Override
			public void close() {
				LIFECYCLE.add("closed");
			}
		};
	}

	private ProtocolPlayer player(PlayerRequest request, ProtocolRelease release) {
		return new ProtocolPlayer() {
			private final MemoryConnection connection = new MemoryConnection();
			private boolean destroyed;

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
				return id();
			}

			@Override
			public @NotNull ProtocolRelease release() {
				return release;
			}

			@Override
			public @NotNull PlayerProfile requestedProfile() {
				return new PlayerProfile(name(), UUID.nameUUIDFromBytes(name().getBytes(StandardCharsets.UTF_8)));
			}

			@Override
			public @Nullable PlayerProfile grantedProfile() {
				return null;
			}

			@Override
			public @NotNull <T> Optional<T> findService(@NotNull Class<T> type) {
				if (type.isInstance(connection))
					return Optional.of(type.cast(connection));
				return Optional.empty();
			}

			@Override
			public boolean destroyed() {
				return destroyed;
			}

			@Override
			public void destroy() {
				destroyed = true;
				connection.disconnect();
			}
		};
	}

	private static final class MemoryConnection implements FixtureConnection {
		private boolean connected;
		private String lastSent = "";

		@Override
		public void connect() {
			connected = true;
		}

		@Override
		public void disconnect() {
			connected = false;
		}

		@Override
		public boolean connected() {
			return connected;
		}

		@Override
		public void send(String payload) {
			if (!connected)
				throw new IllegalStateException("Fixture connection is disconnected");
			lastSent = payload;
		}

		@Override
		public String lastSent() {
			return lastSent;
		}
	}
}
