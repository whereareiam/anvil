package me.whereareiam.anvil.environment.execution.docker.execution.config;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;
import java.util.Map;
import java.util.TreeSet;

/**
 * Docker-only mapping from an agnostic Java requirement to an immutable image reference.
 * Images are keyed by {@code <distribution>:<feature>}, such as {@code temurin:17}; requirements
 * without a distribution use {@code temurin}. Every planned LTS version needs its own mapping.
 */
@Value
@Builder
public class DockerExecutionSettings {
	private static final String DEFAULT_DISTRIBUTION = "temurin";

	/**
	 * Image references keyed by {@code <distribution>:<feature>}.
	 */
	@NotNull
	@Singular("image")
	Map<String, String> images;

	/**
	 * Returns the image mapped to the requirement's distribution and exact feature version.
	 *
	 * @param requirement planned Java requirement carrying an exact feature version
	 * @return image reference
	 * @throws ProvisioningException when the requirement has no feature version or no image is mapped
	 */
	public @NotNull String image(@NotNull JavaRequirement requirement) {
		String key = key(requirement);
		String configured = images.get(key);
		if (configured != null) return configured;

		throw new ProvisioningException("No Docker image configured for Java " + key + "; configured images: "
				+ configured());
	}

	/**
	 * Returns the requirement of the oldest mapped Java that is recent enough, for a JVM that runs on any such Java. Of
	 * several distributions of that version, {@code temurin} is preferred, else the first by name.
	 *
	 * @param featureVersion lowest Java feature version
	 * @return requirement whose {@link #image(JavaRequirement) image} is mapped
	 * @throws ProvisioningException when no image of that version or a newer one is mapped
	 */
	public @NotNull JavaRequirement atLeast(int featureVersion) {
		return images.keySet().stream()
				.map(DockerExecutionSettings::requirement)
				.filter(requirement -> requirement.featureVersion() >= featureVersion)
				.min(Comparator.comparing(JavaRequirement::featureVersion)
						.thenComparing(requirement -> !DEFAULT_DISTRIBUTION.equals(requirement.distribution()))
						.thenComparing(JavaRequirement::distribution))
				.orElseThrow(() -> new ProvisioningException("No Docker image configured for Java " + featureVersion
						+ " or newer; configured images: " + configured()));
	}

	private static JavaRequirement requirement(String key) {
		int separator = key.lastIndexOf(':');
		try {
			return JavaRequirement.builder()
					.distribution(key.substring(0, Math.max(separator, 0)))
					.featureVersion(Integer.parseInt(key.substring(separator + 1)))
					.build();
		} catch (NumberFormatException invalid) {
			throw new ProvisioningException("The Docker image mapping '" + key + "' is not named <distribution>:<feature>, "
					+ "such as temurin:21", invalid);
		}
	}

	private String configured() {
		return images.isEmpty() ? "none" : new TreeSet<>(images.keySet()).toString();
	}

	/**
	 * Returns the key a requirement's image is mapped under, such as {@code temurin:21}.
	 *
	 * @param requirement planned Java requirement carrying an exact feature version
	 * @return {@code <distribution>:<feature>}, with {@code temurin} when the requirement names no distribution
	 * @throws ProvisioningException when the requirement has no feature version
	 */
	public @NotNull String key(@NotNull JavaRequirement requirement) {
		if (requirement.featureVersion() == null)
			throw new ProvisioningException("Java requirement " + requirement + " has no feature version; platform "
					+ "planning selects an exact LTS release before execution");

		String distribution = requirement.distribution() == null
				? DEFAULT_DISTRIBUTION
				: requirement.distribution();

		return distribution + ":" + requirement.featureVersion();
	}
}
