package me.whereareiam.anvil.api.process.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * Selects the executable distribution for a Minecraft server or proxy.
 * A distribution is resolved from its version and build or content checksum, supplied as a local
 * JAR, or obtained from a named build-tool artifact mapping. Any of them can also name the SHA-256
 * its JAR must have.
 *
 * <pre>{@code
 * Distribution.remote("1.21.11", "132");   // Paper build 132
 * Distribution.latest("1.21.11");          // the newest Paper build, manual scenarios only
 * Distribution.local(Path.of("server.jar"));
 * Distribution.remote("1.21.11", "132").toBuilder().sha256(expected).build();
 * }</pre>
 */
@Value
@Builder(toBuilder = true)
public class Distribution {
	@Nullable String version;
	@Nullable BuildSelector build;
	@Nullable Path localJar;
	@Nullable String artifactReference;

	/**
	 * The SHA-256 the JAR must have, as 64 hexadecimal digits, or {@code null} when none is declared. Planning refuses
	 * any other text, and preparation a JAR with other content, on every platform and for local JARs as well.
	 */
	@Nullable String sha256;

	/**
	 * Creates a pinned remote distribution.
	 *
	 * @param version platform or Minecraft version
	 * @param build   immutable provider build identifier; {@link #latest(String)} selects the newest build instead
	 * @return distribution selection
	 * @throws IllegalArgumentException when the build identifier is blank
	 */
	public static @NotNull Distribution remote(@NotNull String version, @NotNull String build) {
		return builder().version(version).build(BuildSelector.build(build)).build();
	}

	/**
	 * Selects the newest build the provider publishes for a version. The build found first is kept, and later
	 * runs use it until one with {@code anvil.refresh=true} looks for a newer build. Only manual scenarios accept
	 * this selection, and only from providers that publish builds.
	 *
	 * @param version platform or Minecraft version
	 * @return distribution selection tracking the latest build
	 */
	public static @NotNull Distribution latest(@NotNull String version) {
		return builder().version(version).build(BuildSelector.latest()).build();
	}

	/**
	 * Selects a remote artifact pinned by its content instead of a supplier build identifier.
	 * The selected platform provider must support checksum-based distribution selection, as Spigot's does. To pin the
	 * content of a build as well, add {@link #sha256()} to its selection.
	 *
	 * @param version exact platform or Minecraft version
	 * @param sha256 expected SHA-256 of the executable artifact
	 * @return content-pinned distribution selection
	 */
	public static @NotNull Distribution pinned(@NotNull String version, @NotNull String sha256) {
		return builder().version(version).sha256(sha256).build();
	}

	/**
	 * Creates a local distribution selection.
	 *
	 * @param jar executable server or proxy JAR
	 * @return distribution selection
	 */
	public static @NotNull Distribution local(@NotNull Path jar) {
		return builder().localJar(jar).build();
	}

	/**
	 * Selects a named artifact supplied by the embedding build tool or engine options.
	 *
	 * @param reference stable artifact name
	 * @return artifact-backed distribution selection
	 */
	public static @NotNull Distribution artifact(@NotNull String reference) {
		return builder().artifactReference(reference).build();
	}

	/**
	 * Returns whether this distribution uses a user-supplied JAR.
	 *
	 * @return whether a local JAR supplies the distribution
	 */
	public boolean isLocal() {
		return localJar != null;
	}

	/**
	 * Returns whether this distribution refers to a named build artifact.
	 *
	 * @return whether a build artifact supplies the distribution
	 */
	public boolean isArtifact() {
		return artifactReference != null;
	}

	/**
	 * Returns whether this distribution intentionally tracks the provider's latest build.
	 *
	 * @return whether the build selector is {@link BuildSelector.Latest}
	 */
	public boolean isLatest() {
		return build instanceof BuildSelector.Latest;
	}
}
