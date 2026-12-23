package me.whereareiam.anvil.platform.neoforge;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Resolves a NeoForge installer, local or from the NeoForged Maven repository, and the server it installs.
 * A remote distribution names the Minecraft version and, as its build, the NeoForge release.
 */
final class NeoForgeDistributionResolver {
	private static final String REPOSITORY = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";
	private static final String CHECKSUM = "[a-fA-F0-9]{64}";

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

		String checksum = distribution.sha256();
		if (checksum != null && !checksum.matches(CHECKSUM))
			throw new PlatformException("NeoForge installer pin must be a 64-digit SHA-256");
	}

	@NotNull ResolvedDistribution resolve(@NotNull MinecraftServer server, @NotNull PlatformContext context) throws IOException {
		validate(server);

		Distribution distribution = server.distribution();
		String description = "NeoForge " + release(distribution) + " for Minecraft " + distribution.version();

		return installed(server, installer(server, context), description, context);
	}

	/**
	 * Installs the server of a local installer that the workbench holds.
	 */
	@NotNull ResolvedDistribution resolveLocal(
			@NotNull MinecraftServer server,
			@NotNull Path installer,
			@NotNull PlatformContext context
	) throws IOException {
		return installed(server, installer, "local NeoForge installer", context);
	}

	private ResolvedDistribution installed(
			MinecraftServer server,
			Path installer,
			String description,
			PlatformContext context
	) throws IOException {
		NeoForgeInstallation installation = installation(server, context);
		installation.install(installer, context.artifactSource());

		return ResolvedDistribution.builder().jar(installation.serverJar()).description(description).build();
	}

	/**
	 * Returns where the server of this distribution is, or will be, installed in the cache: by its release, or by the
	 * content of its local installer.
	 */
	@NotNull NeoForgeInstallation installation(@NotNull MinecraftServer server, @NotNull PlatformContext context) throws IOException {
		Distribution distribution = server.distribution();
		Path root = context.cacheDirectory().resolve("distributions/neoforge");
		if (distribution.isLocal()) return new NeoForgeInstallation(root.resolve("local").resolve(sha256(distribution.localJar())));

		return new NeoForgeInstallation(root.resolve(release(distribution)));
	}

	private Path installer(MinecraftServer server, PlatformContext context) throws IOException {
		Distribution distribution = server.distribution();
		String release = release(distribution);
		URI source = URI.create(REPOSITORY + release + "/neoforge-" + release + "-installer.jar");
		String checksum = distribution.sha256();
		if (checksum == null)
			checksum = context.artifactSource().read(URI.create(source + ".sha256")).strip();
		if (!checksum.matches(CHECKSUM)) throw new PlatformException("NeoForged Maven returned an invalid SHA-256 for NeoForge " + release);

		Path destination = installation(server, context).directory().resolve("neoforge-" + release + "-installer.jar");

		return context.artifactSource().obtain(source, destination, checksum.toLowerCase(Locale.ROOT));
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

	private String sha256(Path file) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(exception);
		}

		try (InputStream input = new DigestInputStream(Files.newInputStream(file), digest)) {
			input.transferTo(OutputStream.nullOutputStream());
		}

		return HexFormat.of().formatHex(digest.digest());
	}
}
