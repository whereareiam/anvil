package me.whereareiam.anvil.environment.execution.docker.image;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.InspectImageResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.docker.DockerCalls;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Translates Docker image operations without exposing docker-java types to image policy code.
 */
public final class DockerImageClient {
	private final DockerClient client;
	private final DockerJavaInspector javaInspector;

	/**
	 * Creates image operations over a Docker client.
	 *
	 * @param client the Docker Engine connection, which its owner closes
	 */
	public DockerImageClient(@NotNull DockerClient client) {
		this.client = client;
		javaInspector = new DockerJavaInspector(client);
	}

	/**
	 * Pulls an image, waiting a few minutes at most.
	 *
	 * @param image the image reference
	 * @throws ProvisioningException when the pull times out or is interrupted
	 */
	public void pull(@NotNull String image) {
		try {
			if (!client.pullImageCmd(image).start().awaitCompletion(5, TimeUnit.MINUTES))
				throw new ProvisioningException("Timed out pulling Docker image " + image);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted pulling Docker image " + image, failure);
		}
	}

	/**
	 * Reads an image's identifier and repository digests.
	 *
	 * @param image the image reference
	 * @return the image's metadata
	 * @throws ProvisioningException when Docker cannot inspect the image, for example because it is missing
	 */
	public @NotNull DockerImageMetadata inspectMetadata(@NotNull String image) {
		InspectImageResponse response = DockerCalls.call("Could not inspect Docker image " + image,
				() -> client.inspectImageCmd(image).exec());
		return new DockerImageMetadata(response.getId(), response.getRepoDigests());
	}

	/**
	 * Reads the JVM properties the image's Java prints.
	 *
	 * @param image the image reference
	 * @return the output of {@code java -XshowSettings:properties -version} in the image
	 * @throws ProvisioningException when Docker cannot run the image's Java
	 */
	public @NotNull String probeJavaRuntime(@NotNull String image) {
		return javaInspector.probe(image);
	}

	/**
	 * An image's identifier and the digests of the repositories it was pulled from.
	 */
	@Getter
	@RequiredArgsConstructor
	public static final class DockerImageMetadata {
		private final @NotNull String id;
		private final @NotNull List<String> repoDigests;
	}
}
