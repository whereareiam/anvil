package me.whereareiam.anvil.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves the distributions of a project that PaperMC publishes, such as Paper or Velocity: a local JAR, or a build
 * from Fill, PaperMC's download service, verified against the checksum Fill names for it. The platform provider of the
 * project keeps one resolver, which also checks a declaration before anything starts.
 *
 * <pre>{@code
 * private final PaperMcDistributionResolver distributions = new PaperMcDistributionResolver("paper", "Paper");
 *
 * public void validateDistribution(MinecraftProcess process) {
 *     distributions.validate(process.distribution());
 * }
 *
 * public ResolvedDistribution resolve(MinecraftProcess process, PlatformContext context) throws IOException {
 *     return distributions.resolve(process.distribution(), context);
 * }
 * }</pre>
 */
@RequiredArgsConstructor
public final class PaperMcDistributionResolver {
	private static final String PROJECTS = "https://fill.papermc.io/v3/projects/";

	private final ObjectMapper mapper = new ObjectMapper();
	/**
	 * Fill's identifier of the project, such as {@code paper}, which also names the project's folder in the cache.
	 */
	private final @NotNull String project;
	/**
	 * The project's name in descriptions and failures, such as {@code Paper}.
	 */
	private final @NotNull String name;

	/**
	 * Checks which build a declaration selects, without asking Fill whether it exists. A local JAR and a named
	 * artifact select no build and pass.
	 *
	 * @param distribution declared distribution
	 * @throws PlatformException when a remote declaration names no version, no build or a pin that is no build number
	 */
	public void validate(@NotNull Distribution distribution) {
		if (distribution.isLocal() || distribution.isArtifact()) return;

		required(distribution.version(), name + " version");
		selected(distribution.build());
	}

	/**
	 * Resolves a distribution of the project. A pinned build is found whatever Anvil's cache holds of earlier builds;
	 * the build the latest-build selector finds is kept until a run refreshes it.
	 *
	 * @param distribution declared distribution, local or remote
	 * @param context prepared context of the process that runs it
	 * @return the executable JAR and its description
	 * @throws PlatformException when the local JAR does not exist, the declaration names no build or a pin that is no
	 *         build number, or Fill does not have the build or cannot be asked for it
	 * @throws IOException if Fill's answer is not JSON
	 */
	public @NotNull ResolvedDistribution resolve(@NotNull Distribution distribution, @NotNull PlatformContext context) throws IOException {
		if (distribution.isLocal()) return local(distribution.localJar(), context);

		String version = required(distribution.version(), name + " version");
		String selected = selected(distribution.build());

		JsonNode build = build(version, selected, context);
		String id = required(build.path("id").asText(), "build number");
		JsonNode download = build.path("downloads").path("server:default");
		String file = required(download.path("name").asText(), "artifact filename");
		if (!Path.of(file).getFileName().toString().equals(file))
			throw new PlatformException("Invalid " + name + " artifact filename: " + file);

		String checksum = required(download.path("checksums").path("sha256").asText(), "artifact SHA-256");
		URI url = URI.create(required(download.path("url").asText(), "artifact URL"));
		Path destination = context.cacheDirectory().resolve("distributions").resolve(project).resolve(version).resolve(id).resolve(file);
		Path jar = context.artifactSource().obtain(url, destination, checksum);

		return ResolvedDistribution.builder().jar(jar).description(name + " " + version + " build " + id).build();
	}

	private ResolvedDistribution local(Path declared, PlatformContext context) {
		Path jar = declared.toAbsolutePath().normalize();
		if (!Files.isRegularFile(jar)) throw new PlatformException(name + " JAR does not exist: " + jar);

		return ResolvedDistribution.builder().jar(context.artifactSource().store(jar)).description("local " + name).build();
	}

	/**
	 * Returns what Fill calls the selected build: its number, or {@code latest}.
	 */
	private String selected(@Nullable BuildSelector selector) {
		if (selector == null) throw new PlatformException(name + " build is required for a remote distribution");

		return switch (selector) {
			case BuildSelector.Latest latest -> "latest";
			case BuildSelector.Build pinned -> number(pinned.id());
		};
	}

	/**
	 * Reads the selected build from its own address. A build number names the same JAR for good, while the version's
	 * list of builds grows with every new one: a kept list lacks the builds that came out after it.
	 */
	private JsonNode build(String version, String build, PlatformContext context) throws IOException {
		URI address = URI.create(PROJECTS + project + "/versions/" + version + "/builds/" + build);

		try {
			return mapper.readTree(context.artifactSource().read(address));
		} catch (ProvisioningException failure) {
			throw new PlatformException("Could not read " + name + " " + version + " build " + build + " from PaperMC: "
					+ failure.getMessage(), failure);
		}
	}

	private String number(String id) {
		if (!id.matches("[1-9][0-9]*")) throw new PlatformException(name + " build must be a positive build number: " + id);
		return id;
	}

	private String required(String value, String label) {
		if (value == null || value.isBlank()) throw new PlatformException(label + " is required for a remote distribution");
		return value;
	}
}
