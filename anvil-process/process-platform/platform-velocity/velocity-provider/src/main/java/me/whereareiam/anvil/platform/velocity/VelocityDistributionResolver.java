package me.whereareiam.anvil.platform.velocity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.exception.ProvisioningException;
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
	private static final String VERSIONS = "https://fill.papermc.io/v3/projects/velocity/versions/";

	private final ObjectMapper mapper = new ObjectMapper();

	ResolvedDistribution resolve(MinecraftProxy process, PlatformContext context) throws IOException {
		var distribution = process.distribution();
		if (distribution.isLocal()) {
			Path jar = distribution.localJar().toAbsolutePath().normalize();
			if (!Files.isRegularFile(jar)) throw new PlatformException("Velocity JAR does not exist: " + jar);

			return ResolvedDistribution.builder().jar(context.artifactSource().store(jar)).description("local Velocity").build();
		}

		String version = required(distribution.version(), "Velocity version");
		BuildSelector selector = distribution.build();
		if (selector == null) throw new PlatformException("Velocity build is required for a remote distribution");

		JsonNode build = build(version, selector, context);
		String id = required(build.path("id").asText(), "build number");
		JsonNode download = build.path("downloads").path("server:default");
		String name = required(download.path("name").asText(), "artifact filename");
		if (!Path.of(name).getFileName().toString().equals(name))
			throw new PlatformException("Invalid Velocity artifact filename: " + name);

		String checksum = required(download.path("checksums").path("sha256").asText(), "artifact SHA-256");
		URI url = URI.create(required(download.path("url").asText(), "artifact URL"));
		Path destination = context.cacheDirectory().resolve("distributions/velocity").resolve(version).resolve(id).resolve(name);
		Path jar = context.artifactSource().obtain(url, destination, checksum);

		return ResolvedDistribution.builder().jar(jar).description("Velocity " + version + " build " + id).build();
	}

	/**
	 * Reads the selected build from its own address. A build number names the same JAR for good, while the version's
	 * list of builds grows with every new one: a kept list lacks the builds that came out after it.
	 */
	private JsonNode build(String version, BuildSelector selector, PlatformContext context) throws IOException {
		String build = switch (selector) {
			case BuildSelector.Latest latest -> "latest";
			case BuildSelector.Build pinned -> number(pinned.id());
		};

		try {
			return mapper.readTree(context.artifactSource().read(URI.create(VERSIONS + version + "/builds/" + build)));
		} catch (ProvisioningException failure) {
			throw new PlatformException("Could not read Velocity " + version + " build " + selector + " from PaperMC: "
					+ failure.getMessage(), failure);
		}
	}

	private String number(String id) {
		if (!id.matches("[0-9]+")) throw new PlatformException("Velocity build must be a build number: " + id);
		return id;
	}

	private String required(String value, String label) {
		if (value == null || value.isBlank()) throw new PlatformException(label + " is required for a remote distribution");
		return value;
	}
}
