package me.whereareiam.anvil.environment.execution.docker.image;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.JavaVersionMismatchException;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.image.ImageLease;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Retains immutable image selection and validates the JVM actually present inside the image.
 */
@RequiredArgsConstructor
public final class DockerImageResolver {
	private final @NotNull ExecutionServices services;
	private final @NotNull DockerImageClient docker;
	private final @NotNull DockerExecutionSettings settings;

	/**
	 * Resolves the oldest mapped image whose Java is recent enough, for a JVM that runs on any such Java.
	 *
	 * @param featureVersion lowest Java feature version
	 * @return validated image identity
	 */
	public @NotNull String resolveAtLeast(int featureVersion) {
		return resolve(settings.atLeast(featureVersion));
	}

	/**
	 * Selects the image a Java process runs in, pulling it when needed, and checks the Java it ships against the
	 * requirement. The image's immutable reference and Java properties are kept in the cache.
	 *
	 * @param requirement the Java the process needs, with an exact feature version
	 * @return the identifier of the image to run
	 * @throws ProvisioningException when the image is unavailable or ships another Java
	 */
	public @NotNull String resolve(@NotNull JavaRequirement requirement) {
		String requested = settings.image(requirement);
		String key = UUID.nameUUIDFromBytes(requested.getBytes(StandardCharsets.UTF_8)).toString();
		Path directory = services.cacheDirectory().resolve("docker-images").resolve(key);

		try (ImageLease ignored = services.imageLocks().acquire(directory)) {
			Path lock = directory.resolve("image");
			String reference = !services.refresh() && Files.isRegularFile(lock)
					? Files.readString(lock)
					: requested;

			DockerImageClient.DockerImageMetadata image = obtain(reference);
			String id = image.id();
			Files.createDirectories(directory);
			Path properties = directory.resolve(id.substring("sha256:".length()) + ".properties");

			String details = Files.isRegularFile(properties)
					? Files.readString(properties)
					: docker.probeJavaRuntime(id);

			validate(details, requirement, requested);
			Files.writeString(properties, details);

			String immutable = image.repoDigests().isEmpty()
					? id
					: image.repoDigests().getFirst();

			Files.writeString(lock, immutable);

			return id;
		} catch (IOException failure) {
			throw new ProvisioningException("Could not retain Docker Java selection " + requested, failure);
		}
	}

	/**
	 * Validates the Java an image ships. The image comes from the Docker execution settings, so an image that
	 * ships another Java feature version names the mapping to change rather than local Java sources; any other
	 * failure, such as probe output that cannot be read, is reported unchanged.
	 */
	void validate(String details, JavaRequirement requirement, String image) {
		try {
			services.runtimeValidator().validate(details, requirement);
		} catch (JavaVersionMismatchException mismatch) {
			String key = settings.key(requirement);
			throw new ProvisioningException(mismatch.getMessage() + "; the Docker execution settings map " + key
					+ " to image " + image + ", so map " + key + " to an image that ships Java "
					+ requirement.featureVersion(), mismatch);
		}
	}

	/**
	 * Makes sure a container process's own image is present: pulled when it is missing, or on every run when
	 * refreshing, and never while offline.
	 *
	 * @param image the image reference
	 */
	public void ensure(@NotNull String image) {
		obtain(image);
	}

	private DockerImageClient.DockerImageMetadata obtain(String reference) {
		if (services.refresh() && !reference.startsWith("sha256:")) docker.pull(reference);

		try {
			return docker.inspectMetadata(reference);
		} catch (ProvisioningException missing) {
			if (services.offline()) throw new ProvisioningException("Docker image is unavailable offline: " + reference, missing);
			docker.pull(reference);
			return docker.inspectMetadata(reference);
		}
	}

}
