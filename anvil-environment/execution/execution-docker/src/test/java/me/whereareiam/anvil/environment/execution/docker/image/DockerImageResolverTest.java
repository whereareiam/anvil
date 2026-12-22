package me.whereareiam.anvil.environment.execution.docker.image;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient;
import me.whereareiam.anvil.api.exception.JavaVersionMismatchException;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.image.ImageLocks;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.process.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import me.whereareiam.anvil.environment.execution.managed.process.PortSelection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DockerImageResolverTest {
	private static final String DOCKER_HOST = "unix:///var/run/docker.sock";

	/**
	 * A client that is never asked anything: validation reaches no Docker daemon.
	 */
	private final DockerClient unused = DockerClientImpl.getInstance(
			DefaultDockerClientConfig.createDefaultConfigBuilder().withDockerHost(DOCKER_HOST).build(),
			new ZerodepDockerHttpClient.Builder().dockerHost(URI.create(DOCKER_HOST)).build());

	@TempDir
	Path directory;

	@AfterEach
	void closeClient() throws IOException {
		unused.close();
	}

	@Test
	void namesTheImageMappingAsTheRemedyForAnImageWithAnotherJava() {
		JavaVersionMismatchException mismatch = new JavaVersionMismatchException(
				"Java at java is Java 17.0.12, but the process requires exactly Java 21");

		var failure = assertThrows(ProvisioningException.class,
				() -> resolver(mismatch).validate("java.version = 17.0.12", request(), "eclipse-temurin:17-jdk"));

		assertEquals(mismatch.getMessage() + "; the Docker execution settings map temurin:21 to image eclipse-temurin:17-jdk, "
				+ "so map temurin:21 to an image that ships Java 21", failure.getMessage());
		assertSame(mismatch, failure.getCause());
	}

	@Test
	void reportsOtherValidationFailuresWithoutTheImageMappingRemedy() {
		for (ProvisioningException other : List.of(
				new ProvisioningException("Java inspection did not report java.version"),
				new ProvisioningException("Java release mismatch: requested 21.0.4+7"))) {
			var failure = assertThrows(ProvisioningException.class,
					() -> resolver(other).validate("unreadable", request(), "eclipse-temurin:21-jdk"));

			assertSame(other, failure);
		}
	}

	private DockerImageResolver resolver(ProvisioningException validation) {
		LocalRuntimePreparation noLocalJava = (request, source) -> {
			throw new AssertionError("A Docker image needs no local Java");
		};
		RuntimeValidator failingValidation = (properties, request) -> {
			throw validation;
		};
		ImageLocks noImageLock = lockDirectory -> {
			throw new AssertionError("Validation takes no image lock");
		};
		ExecutionServices services = new ExecutionServices(
				directory,
				noLocalJava,
				failingValidation,
				noImageLock,
				new PortSelection()
		);
		DockerExecutionSettings settings = DockerExecutionSettings.builder().image("temurin:21", "eclipse-temurin:17-jdk").build();

		return new DockerImageResolver(ExecutionContext.builder().build(), services, new DockerImageClient(unused), settings);
	}

	private ProcessRequest request() {
		return ProcessRequest.builder().name("server").workspace(directory.resolve("server"))
				.javaSelection(JavaSelection.builder().requirement(JavaRequirement.builder().featureVersion(21).build()).build())
				.build();
	}
}
