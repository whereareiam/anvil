package me.whereareiam.anvil.platform.spigot;

import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Resolves content-pinned prebuilt Spigot JARs supplied by GetBukkit.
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

		String checksum = distribution.sha256();
		if (checksum == null || !checksum.matches("[a-fA-F0-9]{64}"))
			throw new PlatformException("GetBukkit Spigot requires a 64-digit SHA-256 pin");
	}

	@NotNull ResolvedDistribution resolve(@NotNull MinecraftServer server, @NotNull PlatformContext context) throws IOException {
		validate(server);

		var distribution = server.distribution();
		String version = distribution.version();
		String checksum = distribution.sha256().toLowerCase(Locale.ROOT);
		URI source = URI.create("https://cdn.getbukkit.org/spigot/spigot-" + version + ".jar");
		Path destination = context.cacheDirectory().resolve("distributions/getbukkit/spigot")
				.resolve(version).resolve(checksum).resolve("spigot-" + version + ".jar");
		// The obtained JAR lies on the workbench, which verified it against the pin.
		Path jar = context.artifactSource().obtain(source, destination, checksum);

		return ResolvedDistribution.builder().jar(jar).description("GetBukkit Spigot " + version + " (SHA-256 " + checksum + ")").build();
	}
}
