package me.whereareiam.anvil.platform.spigot;

import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.distribution.model.Sha256;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.net.URI;

/**
 * Finds content-pinned prebuilt Spigot JARs supplied by GetBukkit.
 */
final class SpigotDistributionResolver {
	void validate(@NotNull MinecraftServer server) {
		var distribution = server.distribution();
		if (distribution.isLocal() || distribution.isArtifact()) return;
		String version = distribution.version();
		if (version == null || !version.matches("[0-9]+(?:\\.[0-9]+){1,2}"))
			throw new PlatformException("GetBukkit requires an exact numeric Minecraft version");
		if (distribution.build() != null)
			throw new PlatformException("GetBukkit does not use BuildTools build IDs; use Distribution.pinned(version, sha256)");

		if (distribution.sha256() == null) throw new PlatformException("GetBukkit Spigot requires a 64-digit SHA-256 pin");
	}

	/**
	 * Locates the JAR of a version. GetBukkit's address names only the version and it publishes no checksum, so the
	 * cache keeps each content that a declaration names apart.
	 */
	@NotNull RemoteDistribution locate(@NotNull MinecraftServer server, @NotNull PlatformContext context) {
		validate(server);

		var distribution = server.distribution();
		String version = distribution.version();
		String file = "spigot-" + version + ".jar";

		return RemoteDistribution.builder()
				.uri(URI.create("https://cdn.getbukkit.org/spigot/" + file))
				.destination(context.cacheDirectory().resolve("distributions/getbukkit/spigot")
						.resolve(version).resolve(Sha256.parse(distribution.sha256()).toString()).resolve(file))
				.description("GetBukkit Spigot " + version)
				.build();
	}
}
