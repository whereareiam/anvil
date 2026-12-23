package external.tooling;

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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * In-memory protocol library fixture for host capabilities; it does not emulate Minecraft packets.
 */
public final class FixtureLibrary implements ProtocolLibraryProvider {
	private static final String ID = "fixture-tooling";

	@Override public @NotNull String id() { return ID; }

	@Override public @NotNull List<ProtocolRelease> releases(@NotNull ProtocolLibraryContext context) {
		MinecraftVersion version = MinecraftVersion.parse("1.21.11");
		return List.of(ProtocolRelease.builder().libraryVersion("fixture").minecraftVersion(version)
				.verifiedVersion(version).protocolNumber(774).javaVersion(21).build());
	}

	@Override public @NotNull ProtocolLibrary create(@NotNull ProtocolLibraryContext context, @NotNull ProtocolWorkerLauncher workers) {
		List<ProtocolRelease> releases = releases(context);
		return new ProtocolLibrary() {
			@Override public @NotNull String id() { return ID; }
			@Override public @NotNull List<ProtocolRelease> releases() { return releases; }
			@Override public @NotNull ProtocolPlayer create(@NotNull PlayerRequest request) {
				return new ProtocolPlayer() {
					private final PlayerProfile requested = new PlayerProfile(request.name(), UUID.randomUUID());
					private boolean destroyed;
					@Override public @NotNull String name() { return request.name(); }
					@Override public @NotNull MinecraftVersion clientVersion() { return request.clientVersion(); }
					@Override public @NotNull String libraryId() { return ID; }
					@Override public @NotNull ProtocolRelease release() { return releases.getFirst(); }
					@Override public @NotNull PlayerProfile requestedProfile() { return requested; }
					@Override public @Nullable PlayerProfile grantedProfile() { return null; }
					@Override public @NotNull <T> Optional<T> findService(@NotNull Class<T> type) { return Optional.empty(); }
					@Override public boolean destroyed() { return destroyed; }
					@Override public void destroy() { destroyed = true; }
				};
			}
			@Override public void close() { }
		};
	}
}
