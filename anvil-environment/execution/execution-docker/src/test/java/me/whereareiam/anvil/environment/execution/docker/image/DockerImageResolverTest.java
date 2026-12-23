package me.whereareiam.anvil.environment.execution.docker.image;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient;
import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.exception.JavaVersionMismatchException;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.image.ImageLocks;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import me.whereareiam.anvil.environment.execution.managed.process.PortSelection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DockerImageResolverTest {
	private static final String DOCKER_HOST = "unix:///var/run/docker.sock";

	/**
	 * A client that is never asked anything: validation reaches no Docker daemon.
	 */
	private final DockerClient unused = client(DOCKER_HOST);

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

	@Test
	void pullsNoMissingImageWhereTheMachineIsOffline() throws IOException {
		try (var docker = new ImageEngine(false)) {
			var failure = assertThrows(ProvisioningException.class,
					() -> docker.resolver(services(acceptAnyJava()).offline(true).build()).ensure("redis:7"));

			assertEquals("Docker image is unavailable offline: redis:7", failure.getMessage());
			assertEquals(0, docker.pulls.get());
		}
	}

	@Test
	void pullsAnImageItHasAgainOnlyWhereTheMachineRefreshes() throws IOException {
		try (var docker = new ImageEngine(true)) {
			docker.resolver(services(acceptAnyJava()).build()).ensure("redis:7");
			assertEquals(0, docker.pulls.get());

			docker.resolver(services(acceptAnyJava()).refresh(true).build()).ensure("redis:7");
			assertEquals(1, docker.pulls.get());
		}
	}

	private DockerImageResolver resolver(ProvisioningException validation) {
		RuntimeValidator failingValidation = (properties, request) -> {
			throw validation;
		};
		DockerExecutionSettings settings = DockerExecutionSettings.builder().image("temurin:21", "eclipse-temurin:17-jdk").build();

		return new DockerImageResolver(services(failingValidation).build(), new DockerImageClient(unused), settings);
	}

	private ExecutionServices.ExecutionServicesBuilder services(RuntimeValidator validator) {
		LocalRuntimePreparation noLocalJava = (request, source) -> {
			throw new AssertionError("A Docker image needs no local Java");
		};
		ImageLocks noImageLock = lockDirectory -> {
			throw new AssertionError("Only resolving a Java image takes its lock");
		};

		return ExecutionServices.builder()
				.cacheDirectory(directory)
				.localRuntime(noLocalJava)
				.runtimeValidator(validator)
				.imageLocks(noImageLock)
				.ports(new PortSelection());
	}

	private static RuntimeValidator acceptAnyJava() {
		return (properties, request) -> { };
	}

	private ProcessRequest request() {
		return ProcessRequest.builder().name("server").workspace(directory.resolve("server"))
				.javaSelection(JavaSelection.builder().requirement(JavaRequirement.builder().featureVersion(21).build()).build())
				.build();
	}

	private static DockerClient client(String host) {
		return DockerClientImpl.getInstance(
				DefaultDockerClientConfig.createDefaultConfigBuilder().withDockerHost(host).build(),
				new ZerodepDockerHttpClient.Builder().dockerHost(URI.create(host)).build());
	}

	/**
	 * Answers as a Docker Engine that has either every image or none, and counts the pulls it is asked for.
	 */
	private static final class ImageEngine implements AutoCloseable {
		private static final String INSPECTED = "{\"Id\":\"sha256:0123\",\"RepoDigests\":[]}";
		private static final String PULLED = "{\"status\":\"Status: Image is up to date for redis:7\"}";
		private static final String MISSING = "{\"message\":\"No such image\"}";

		private final AtomicInteger pulls = new AtomicInteger();
		private final HttpServer server;
		private final DockerClient client;

		private ImageEngine(boolean hasImages) throws IOException {
			server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			server.createContext("/", exchange -> {
				boolean pull = exchange.getRequestMethod().equals("POST");
				if (pull) pulls.incrementAndGet();

				byte[] answer = (pull ? PULLED : hasImages ? INSPECTED : MISSING).getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(pull || hasImages ? 200 : 404, answer.length);
				exchange.getResponseBody().write(answer);
				exchange.close();
			});
			server.start();
			client = client("tcp://127.0.0.1:" + server.getAddress().getPort());
		}

		private DockerImageResolver resolver(ExecutionServices services) {
			return new DockerImageResolver(services, new DockerImageClient(client), DockerExecutionSettings.builder().build());
		}

		@Override
		public void close() throws IOException {
			client.close();
			server.stop(0);
		}
	}
}
