package me.whereareiam.anvil.environment.execution.docker.execution.config;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DockerExecutionSettingsTest {
	private final DockerExecutionSettings settings = DockerExecutionSettings.builder()
			.image("temurin:11", "eclipse-temurin:11-jdk")
			.image("temurin:17", "eclipse-temurin:17-jdk")
			.image("graalvm-community:21", "ghcr.io/graalvm/jdk-community:21")
			.build();

	@Test
	void mapsTheExactPlannedFeatureVersionPerDistribution() {
		assertEquals("eclipse-temurin:11-jdk", settings.image(JavaRequirement.builder().featureVersion(11).build()));
		assertEquals(
				"eclipse-temurin:17-jdk",
				settings.image(JavaRequirement.builder().featureVersion(17).distribution("temurin").build())
		);
		assertEquals("ghcr.io/graalvm/jdk-community:21",
				settings.image(JavaRequirement.builder().featureVersion(21).distribution("graalvm-community").build()));
	}

	@Test
	void namesTheMissingKeyAndEveryConfiguredImage() {
		var missing = assertThrows(ProvisioningException.class, () -> settings.image(JavaRequirement.builder().featureVersion(21).build()));
		assertEquals("No Docker image configured for Java temurin:21; configured images: "
				+ "[graalvm-community:21, temurin:11, temurin:17]", missing.getMessage());

		var unplanned = assertThrows(ProvisioningException.class, () -> settings.image(JavaRequirement.builder().build()));
		assertTrue(unplanned.getMessage().contains("has no feature version"), unplanned.getMessage());
	}

	@Test
	void choosesTheOldestImageThatIsRecentEnoughAndPrefersTemurin() {
		var two = DockerExecutionSettings.builder()
				.images(settings.images()).image("temurin:25", "eclipse-temurin:25-jdk").image("corretto:25", "amazoncorretto:25").build();

		assertEquals("graalvm-community:21", two.key(two.atLeast(21)));
		assertEquals("temurin:17", two.key(two.atLeast(12)));
		assertEquals("temurin:25", two.key(two.atLeast(22)));

		var none = assertThrows(ProvisioningException.class, () -> settings.atLeast(25));
		assertEquals("No Docker image configured for Java 25 or newer; configured images: "
				+ "[graalvm-community:21, temurin:11, temurin:17]", none.getMessage());
	}

	@Test
	void keysImagesByDistributionAndFeatureVersionDefaultingToTemurin() {
		assertEquals("temurin:25", settings.key(JavaRequirement.builder().featureVersion(25).build()));
		assertEquals("graalvm-community:21",
				settings.key(JavaRequirement.builder().featureVersion(21).distribution("graalvm-community").build()));
	}
}
