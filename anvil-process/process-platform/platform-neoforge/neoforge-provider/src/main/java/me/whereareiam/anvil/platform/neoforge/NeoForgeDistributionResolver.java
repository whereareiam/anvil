package me.whereareiam.anvil.platform.neoforge;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.distribution.model.Sha256;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;

/**
 * Finds the installer of a NeoForge release in the NeoForged Maven repository, and the server that an installer, local
 * or downloaded, installs. A remote distribution names the Minecraft version and, as its build, the NeoForge release.
 */
final class NeoForgeDistributionResolver {
	private static final String REPOSITORY = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";

	void validate(@NotNull MinecraftServer server) {
		Distribution distribution = server.distribution();
		if (distribution.isLocal() || distribution.isArtifact()) return;

		String version = distribution.version();
		if (version == null || !version.matches("[0-9]+(?:\\.[0-9]+){1,2}"))
			throw new PlatformException("NeoForge requires an exact numeric Minecraft version");

		String release = release(distribution);
		String prefix = releasePrefix(MinecraftVersion.parse(version));
		if (!release.startsWith(prefix))
			throw new PlatformException("NeoForge release " + release + " is not a release for Minecraft " + version
					+ ", whose releases start with " + prefix);
	}

	/**
	 * Locates the installer of a release. The repository names its checksum in a document of its own, which is read only
	 * when the declaration names none, so an offline run with a declared one needs nothing but the kept installer.
	 */
	@NotNull RemoteDistribution locate(@NotNull MinecraftServer server, @NotNull PlatformContext context) throws IOException {
		validate(server);

		Distribution distribution = server.distribution();
		String release = release(distribution);
		String file = "neoforge-" + release + "-installer.jar";
		URI installer = URI.create(REPOSITORY + release + "/" + file);

		return RemoteDistribution.builder()
				.uri(installer)
				.destination(installation(server, context).directory().resolve(file))
				.sha256(distribution.sha256() == null ? published(installer, context) : null)
				.description("NeoForge " + release + " for Minecraft " + distribution.version())
				.build();
	}

	private String published(URI installer, PlatformContext context) {
		return context.artifactSource().read(URI.create(installer + ".sha256")).strip();
	}

	/**
	 * Installs the server with its installer, which the workbench holds, and returns the JAR that starts it.
	 */
	@NotNull Path executable(
			@NotNull MinecraftServer server,
			@NotNull Path installer,
			@NotNull PlatformContext context
	) throws IOException {
		NeoForgeInstallation installation = installation(server, context);
		installation.install(installer, context.artifactSource());

		return installation.serverJar();
	}

	/**
	 * Returns where the server of this distribution is, or will be, installed in the cache: by its release, and by the
	 * content of its installer when that is declared or the installer is local. A server that another installer of the
	 * release installed is thus never started for it.
	 */
	@NotNull NeoForgeInstallation installation(@NotNull MinecraftServer server, @NotNull PlatformContext context) throws IOException {
		Distribution distribution = server.distribution();
		Path root = context.cacheDirectory().resolve("distributions/neoforge");
		if (distribution.isLocal())
			return new NeoForgeInstallation(root.resolve("local").resolve(Sha256.of(distribution.localJar()).toString()));

		Path release = root.resolve(release(distribution));
		String declared = distribution.sha256();

		return new NeoForgeInstallation(declared == null ? release : release.resolve(Sha256.parse(declared).toString()));
	}

	private String release(Distribution distribution) {
		if (distribution.build() instanceof BuildSelector.Build release) return release.id();

		throw new PlatformException("NeoForge requires an exact NeoForge release as its build, "
				+ "such as Distribution.remote(\"1.21.11\", \"21.11.45\")");
	}

	/**
	 * NeoForge releases drop Minecraft's leading {@code 1.}: {@code 1.21.11} is {@code 21.11.x} and
	 * {@code 1.21} is {@code 21.0.x}. From Minecraft 26 on they keep the whole version, {@code 26.1.2.x}.
	 */
	private String releasePrefix(MinecraftVersion version) {
		if (version.component(0) == 1) return version.component(1) + "." + version.component(2) + ".";

		return version.component(0) + "." + version.component(1) + "." + version.component(2) + ".";
	}
}
