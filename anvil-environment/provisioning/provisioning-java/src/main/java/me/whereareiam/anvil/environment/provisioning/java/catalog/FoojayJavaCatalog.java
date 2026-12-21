package me.whereareiam.anvil.environment.provisioning.java.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import lombok.Value;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaPackageSource;
import me.whereareiam.anvil.environment.provisioning.java.distribution.JavaDistributionDescriptor;
import me.whereareiam.anvil.environment.provisioning.java.installation.JavaPlatform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Resolves verified JDK packages through the Foojay Disco catalog.
 */
public final class FoojayJavaCatalog {
	private final JavaPackageSource packages;
	private final Map<String, JavaDistributionDescriptor> distributions;
	private final ObjectMapper mapper = new ObjectMapper();

	/**
	 * Creates a Foojay catalog backed by the providers selected by the resolver.
	 *
	 * @param packages Java package source used for catalog requests
	 * @param distributions providers keyed by their Anvil distribution identifiers
	 */
	public FoojayJavaCatalog(@NotNull JavaPackageSource packages, @NotNull Map<String, JavaDistributionDescriptor> distributions) {
		this.packages = packages;
		this.distributions = Map.copyOf(distributions);
	}

	public @NotNull Package select(
			@NotNull String distribution,
			int version,
			@Nullable String release,
			@NotNull JavaPlatform platform
	) throws IOException {
		JavaDistributionDescriptor provider = distributions.get(distribution);
		if (provider == null) throw new ProvisioningException("Unsupported Java distribution: " + distribution);
		String distro = provider.catalogId();
		String selectedVersion = release == null ? Integer.toString(version) : release;
		String query = "https://api.foojay.io/disco/v3.0/packages?package_type=jdk&latest=available"
				+ "&version=" + URLEncoder.encode(selectedVersion, StandardCharsets.UTF_8)
				+ "&distro=" + URLEncoder.encode(distro, StandardCharsets.UTF_8)
				+ "&operating_system=" + platform.os().word() + "&architecture=" + platform.architecture().word()
				+ "&archive_type=" + platform.archiveType().word()
				+ (platform.libc() == null ? "" : "&libc_type=" + platform.libc().word())
				+ "&directly_downloadable=true";

		JsonNode result;
		try {
			result = tree(packages.catalog(URI.create(query), this::listsPackages)).path("result");
		} catch (ProvisioningException missing) {
			throw new ProvisioningException("Found no Java package for " + distro + " " + selectedVersion + " on Foojay"
					+ alternative(provider), missing);
		}

		String id = result.get(0).path("id").asText();
		JsonNode packageInfo = tree(packages.catalog(URI.create("https://api.foojay.io/disco/v3.0/ids/" + id), this::describesPackage))
				.path("result").path(0);

		return archive(packageInfo.path("direct_download_uri").asText(), packageInfo.path("checksum").asText());
	}

	/**
	 * Names a distribution that publishes every LTS release, when the one that found nothing does not.
	 */
	private String alternative(JavaDistributionDescriptor provider) {
		if (provider.publishesEveryLts()) return "";

		return distributions.values().stream()
				.filter(JavaDistributionDescriptor::publishesEveryLts)
				.map(JavaDistributionDescriptor::id)
				.sorted()
				.findFirst()
				.map(id -> "; distribution " + id + " publishes every LTS release")
				.orElse("");
	}

	private Package archive(String url, String checksum) {
		if (!url.startsWith("https://") || !checksum.matches("[a-fA-F0-9]{64}"))
			throw new ProvisioningException("Foojay returned an invalid JDK package");

		return new Package(URI.create(url), checksum.toLowerCase(), url.endsWith(".zip")
				? ".zip"
				: ".tar.gz");
	}

	/**
	 * Whether a search found a package. Foojay answers a search it cannot serve with an empty result now and then,
	 * which must not be kept as the answer for every later run.
	 */
	private boolean listsPackages(String document) {
		JsonNode result = tree(document).path("result");
		return result.isArray() && !result.isEmpty();
	}

	private boolean describesPackage(String document) {
		JsonNode packageInfo = tree(document).path("result").path(0);
		return packageInfo.path("direct_download_uri").asText().startsWith("https://")
				&& packageInfo.path("checksum").asText().matches("[a-fA-F0-9]{64}");
	}

	private JsonNode tree(String document) {
		try {
			return mapper.readTree(document);
		} catch (IOException unreadable) {
			return MissingNode.getInstance();
		}
	}

	@Value
	public static class Package {
		@NotNull URI uri;
		@NotNull String sha256;
		@NotNull String extension;
	}
}
