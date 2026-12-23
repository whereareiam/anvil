package me.whereareiam.anvil.platform.api.distribution.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.nio.file.Path;

/**
 * Where the JAR of a remote build is, as a {@link PlatformProvider} locates it, and where the cache keeps it.
 * Preparation downloads the JAR and checks its content, so a provider does neither.
 *
 * <pre>{@code
 * RemoteDistribution.builder()
 *         .uri(URI.create("https://example.org/builds/42/example.jar"))
 *         .destination(context.cacheDirectory().resolve("distributions/example/42/example.jar"))
 *         .sha256(build.sha256())
 *         .description("Example build 42")
 *         .build();
 * }</pre>
 */
@Value
@Builder
public class RemoteDistribution {
	/**
	 * Address the JAR is downloaded from.
	 */
	@NotNull URI uri;

	/**
	 * Where the JAR is kept, below {@link PlatformContext#cacheDirectory()}. Each build needs a file of its own, because
	 * later runs use the one that is there.
	 */
	@NotNull Path destination;

	/**
	 * The SHA-256 the publisher names for the JAR, or {@code null} when it names none. The JAR is checked against it
	 * unless the declaration names one, and a declaration that names another one is refused before the download. A
	 * provider that needs a request of its own to learn it leaves it out when the declaration names one, so an offline
	 * run does without the answer.
	 */
	@Nullable String sha256;

	/**
	 * The build as failures name it, such as {@code Paper 1.21.11 build 133}.
	 */
	@NotNull String description;
}
