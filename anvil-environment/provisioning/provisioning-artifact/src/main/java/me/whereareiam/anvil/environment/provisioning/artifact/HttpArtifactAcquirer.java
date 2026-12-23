package me.whereareiam.anvil.environment.provisioning.artifact;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.provisioning.artifact.api.ArtifactAcquirer;
import me.whereareiam.anvil.environment.provisioning.artifact.api.ArtifactInstallerCommand;
import me.whereareiam.anvil.environment.provisioning.artifact.api.storage.ArtifactEntry;
import me.whereareiam.anvil.environment.provisioning.artifact.api.storage.ArtifactStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Predicate;

/**
 * Acquires verified artifacts and metadata over HTTP into shared cache entries, following one acquisition policy, and
 * runs vendor installers into installed directories it publishes through the same entries.
 */
public final class HttpArtifactAcquirer implements ArtifactAcquirer {
	private final @NotNull Path root;
	private final @NotNull ArtifactStorage storage;
	private final @NotNull HttpDownloads downloads;
	private final boolean offline;
	private final boolean refresh;

	/**
	 * Creates an artifact resolver using coordinated artifact file storage and a transport, both borrowed: resolvers
	 * with other policies may share them.
	 *
	 * @param root      shared directory containing acquisition metadata
	 * @param storage   exclusive artifact access and verified file publication
	 * @param downloads HTTP transport, whose owner closes it after its borrowers have finished
	 * @param offline   whether only previously cached artifacts and metadata may be used
	 * @param refresh   whether resolution metadata is downloaded again when requested
	 * @throws IllegalArgumentException if offline and refresh are both enabled
	 */
	public HttpArtifactAcquirer(
			@NotNull Path root,
			@NotNull ArtifactStorage storage,
			@NotNull HttpDownloads downloads,
			boolean offline,
			boolean refresh
	) {
		if (offline && refresh) throw new IllegalArgumentException("Offline and refresh cannot be combined");

		this.root = root.toAbsolutePath().normalize();
		this.storage = storage;
		this.downloads = downloads;
		this.offline = offline;
		this.refresh = refresh;
	}

	/**
	 * Returns matching cached bytes or downloads and verifies a replacement before publishing it.
	 * The previous destination remains available if downloading or checksum verification fails.
	 *
	 * @param uri            artifact source
	 * @param destination    local artifact path
	 * @param expectedSha256 expected checksum, or null when the provider permits an unpinned artifact
	 * @return normalized artifact path
	 */
	@Override
	public @NotNull Path obtain(@NotNull URI uri, @NotNull Path destination, @Nullable String expectedSha256) {
		Path target = destination.toAbsolutePath().normalize();
		try (ArtifactEntry entry = storage.open(target)) {
			if (Files.isRegularFile(target) && matches(target, expectedSha256)) return target;
			if (offline) throw new ProvisioningException("Artifact is unavailable offline: " + uri);

			return entry.replace(staging -> {
				downloads.download(uri, staging);
				if (!matches(staging, expectedSha256)) throw new ProvisioningException("SHA-256 mismatch for " + uri);

				return target;
			});
		} catch (IOException failure) {
			throw new ProvisioningException("Could not cache " + uri, failure);
		}
	}

	/**
	 * Returns the installed directory, running the vendor installer under the destination's exclusive entry when it
	 * is absent. Offline, only a directory installed before can be used, because installers download what they
	 * install.
	 *
	 * @param destination installed directory inside the cache
	 * @param command     the installer to run into an empty staging directory
	 * @return normalized installed directory
	 */
	@Override
	public @NotNull Path install(@NotNull Path destination, @NotNull ArtifactInstallerCommand command) {
		Path target = destination.toAbsolutePath().normalize();
		try (ArtifactEntry entry = storage.open(target)) {
			if (Files.isDirectory(target)) return target;
			if (offline) throw new ProvisioningException("Installation is unavailable offline: " + target);

			return entry.replaceDirectory(staging -> {
				new InstallerRun(command, target.resolveSibling(target.getFileName() + "-install.log")).into(staging);
				return target;
			});
		} catch (IOException failure) {
			throw new ProvisioningException("Could not install " + target, failure);
		}
	}

	/**
	 * Reads cached UTF-8 metadata, downloading it when missing, unusable or when refresh is enabled.
	 * A downloaded response that is not usable is not published, so the previous entry stays as it was.
	 *
	 * @param uri    metadata source and cache identity
	 * @param usable whether a response answers the caller's request
	 * @return usable metadata contents
	 */
	@Override
	public @NotNull String read(@NotNull URI uri, @NotNull Predicate<String> usable) {
		try (ArtifactEntry entry = storage.open(metadata(uri))) {
			Path target = entry.path();
			if (Files.isRegularFile(target) && !refresh) {
				String cached = Files.readString(target);
				if (usable.test(cached)) return cached;
			}
			if (offline) throw new ProvisioningException("Resolution metadata is unavailable offline: " + uri);

			return entry.replace(staging -> {
				downloads.download(uri, staging);
				String body = Files.readString(staging);
				if (!usable.test(body)) throw new ProvisioningException("Resolution metadata has no usable answer: " + uri);

				return body;
			});
		} catch (IOException failure) {
			throw new ProvisioningException("Could not read resolution metadata: " + uri, failure);
		}
	}

	private boolean matches(@NotNull Path file, @Nullable String expected) throws IOException {
		if (expected == null) return true;

		MessageDigest digest = sha256();
		try (InputStream stream = Files.newInputStream(file)) {
			byte[] buffer = new byte[65536];
			int count;
			while ((count = stream.read(buffer)) >= 0)
				digest.update(buffer, 0, count);
		}

		return expected.equalsIgnoreCase(HexFormat.of().formatHex(digest.digest()));
	}

	private Path metadata(URI uri) {
		byte[] key = sha256().digest(uri.toString().getBytes(StandardCharsets.UTF_8));
		return root.resolve("metadata").resolve(HexFormat.of().formatHex(key) + ".json");
	}

	private MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException failure) {
			throw new IllegalStateException("SHA-256 is unavailable", failure);
		}
	}
}
