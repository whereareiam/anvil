package me.whereareiam.anvil.platform.velocity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves local artifacts or checksum-pinned Velocity builds from PaperMC Fill.
 */
final class VelocityDistributionResolver {
	private final ObjectMapper mapper = new ObjectMapper();

	ResolvedDistribution resolve(MinecraftProxy process, PlatformContext context) throws IOException {
		var distribution = process.distribution();
		if (distribution.isLocal()) {
			Path jar = distribution.localJar().toAbsolutePath().normalize();
			if (!Files.isRegularFile(jar)) throw new PlatformException("Velocity JAR does not exist: " + jar);

			return ResolvedDistribution.builder().jar(context.artifactSource().store(jar)).description("local Velocity").build();
		}

		String version = required(distribution.version(), "Velocity version");
		BuildSelector build = distribution.build();
		if (build == null) throw new PlatformException("Velocity build is required for a remote distribution");
		URI metadata = URI.create("https://fill.papermc.io/v3/projects/velocity/versions/" + version + "/builds");
		JsonNode selected = selectBuild(mapper.readTree(context.artifactSource().read(metadata)), build);
		JsonNode download = selected.path("downloads").path("server:default");

		String name = required(download.path("name").asText(), "artifact filename");
		if (!Path.of(name).getFileName().toString().equals(name))
			throw new PlatformException("Invalid Velocity artifact filename: " + name);

		String checksum = required(download.path("checksums").path("sha256").asText(), "artifact SHA-256");
		URI url = URI.create(required(download.path("url").asText(), "artifact URL"));
		Path destination = context.cacheDirectory().resolve("distributions/velocity")
				.resolve(version).resolve(selected.path("id").asText()).resolve(name);
		Path jar = context.artifactSource().obtain(url, destination, checksum);

		return ResolvedDistribution.builder().jar(jar)
				.description("Velocity " + version + " build " + selected.path("id").asText()).build();
	}

	private JsonNode selectBuild(JsonNode builds, BuildSelector requested) {
		if (builds == null || !builds.isArray()) throw new PlatformException("Invalid PaperMC Fill build response for Velocity");
		for (JsonNode build : builds)
			if (selects(requested, build)) return build;
		throw new PlatformException("Velocity build " + requested + " was not found");
	}

	private boolean selects(BuildSelector requested, JsonNode build) {
		return switch (requested) {
			case BuildSelector.Latest latest -> true;
			case BuildSelector.Build pinned -> pinned.id().equals(build.path("id").asText());
		};
	}

	private String required(String value, String label) {
		if (value == null || value.isBlank()) throw new PlatformException(label + " is required for a remote distribution");
		return value;
	}
}
