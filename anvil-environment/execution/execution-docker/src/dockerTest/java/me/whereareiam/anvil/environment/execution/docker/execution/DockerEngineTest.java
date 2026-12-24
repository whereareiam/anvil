package me.whereareiam.anvil.environment.execution.docker.execution;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.image.ImageLocks;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.ImageLaunch;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ContainerImage;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import me.whereareiam.anvil.environment.execution.docker.DockerEngine;
import me.whereareiam.anvil.environment.execution.docker.DockerNetwork;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import me.whereareiam.anvil.environment.execution.docker.model.ImageContainerConfiguration;
import me.whereareiam.anvil.environment.execution.managed.process.PortSelection;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs against the Docker engine of the machine, in the {@code dockerTest} suite. The image comes from the
 * {@code anvil.docker.testImage} Gradle property, which CI caches under the same reference.
 */
class DockerEngineTest {
	private static final String IMAGE = System.getProperty("anvil.docker.testImage");

	private final Path directory = Path.of("build", "docker-smoke", UUID.randomUUID().toString()).toAbsolutePath();

	/**
	 * Makes the image available before any test inspects it, pulling it only when the engine does not have it yet.
	 */
	@BeforeAll
	static void provideTheImage() {
		assertNotNull(IMAGE, "Run the Docker engine tests through the dockerTest task, which names their image");
		try (DockerEngine docker = new DockerEngine()) {
			try {
				docker.images().inspectMetadata(IMAGE);
			} catch (ProvisioningException missing) {
				docker.images().pull(IMAGE);
			}
		}
	}

	@AfterEach
	void removePreparedFiles() throws IOException {
		if (!Files.exists(directory)) return;
		try (var files = Files.walk(directory)) {
			for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
		}
	}

	@Test
	void usesTheDockerEngineApiForNetworkAndImageInspection() {
		try (DockerEngine docker = new DockerEngine()) {
			String network = "anvil-test-" + UUID.randomUUID();
			try (DockerNetwork created = docker.createNetwork(network, true)) {
				assertFalse(created.id().isBlank());
				assertTrue(docker.images().inspectMetadata(IMAGE).id().startsWith("sha256:"));
				assertTrue(docker.images().probeJavaRuntime(IMAGE).contains("Property settings"));
			}
		}
	}

	@Test
	void coordinatesAndValidatesTheImageThenRunsThePreparedCommand() throws Exception {
		ReentrantLock metadata = new ReentrantLock();
		AtomicBoolean validated = new AtomicBoolean();
		RuntimeValidator validationUnderLock = (properties, requirement) -> {
			assertTrue(metadata.isHeldByCurrentThread());
			assertTrue(properties.contains("java.specification.version = 21"));
			assertEquals(21, requirement.featureVersion());
			validated.set(true);
		};
		ImageLocks metadataLock = path -> {
			assertTrue(path.startsWith(directory.resolve("docker-images")));
			metadata.lock();
			return metadata::unlock;
		};
		ExecutionServices services = ExecutionServices.builder()
				.cacheDirectory(directory)
				.workDirectory(directory)
				.localRuntime(noHostJava())
				.runtimeValidator(validationUnderLock)
				.imageLocks(metadataLock)
				.ports(new PortSelection())
				.build();
		run(services, process -> {
			assertTrue(validated.get());
			assertFalse(metadata.isLocked());
			var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
			assertEquals("READY", output.readLine());
			process.input().write("stop\n".getBytes(StandardCharsets.UTF_8));
			process.input().flush();
			assertTrue(process.await(Duration.ofSeconds(30)));
		});
	}

	@Test
	void aJavaProcessRunsUntilItsConsoleTakesTheStopCommand() throws Exception {
		run(plainServices(), process -> {
			var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
			assertEquals("READY", output.readLine());
			assertFalse(process.await(Duration.ofSeconds(2)), "the process ended without its stop command");

			process.input().write("stop\n".getBytes(StandardCharsets.UTF_8));
			process.input().flush();

			assertTrue(process.await(Duration.ofSeconds(30)), "the process did not take its stop command");
		});
	}

	/**
	 * Cleaning up after the test deletes the folder too, which fails on a Linux engine when it belongs to root.
	 */
	@Test
	void whatAServerWritesBelongsToTheOwnerOfItsWorkspace() throws Exception {
		run(plainServices(), process -> {
			assertEquals(0, process.execute(Duration.ofSeconds(30), "sh", "-c", "mkdir world && touch world/level.dat").exitCode());

			Path workspace = directory.resolve("work");
			assertEquals(Files.getOwner(workspace), Files.getOwner(workspace.resolve("world")));
			assertEquals(Files.getOwner(workspace), Files.getOwner(workspace.resolve("world/level.dat")));
		});
	}

	/**
	 * A container can end between Anvil's look at it and its request, so Docker's refusal means the work is done.
	 */
	@Test
	void anEndedContainerNeedsNoStopping() throws Exception {
		try (var docker = new DockerEngine();
		     DockerNetwork network = docker.createNetwork("anvil-test-" + UUID.randomUUID(), true)) {
			Container container = docker.containers().createImage(ImageContainerConfiguration.builder()
					.name("anvil-process-" + UUID.randomUUID())
					.network(network.id())
					.alias("ended")
					.image(IMAGE)
					.command(List.of("true"))
					.build());
			try {
				container.start();
				container.awaitExit(Duration.ofSeconds(30));

				assertDoesNotThrow(() -> container.stop(true));
				assertDoesNotThrow(() -> container.stop(false));
				assertDoesNotThrow(container::pause);
				assertDoesNotThrow(container::unpause);
			} finally {
				container.remove();
			}
		}
	}

	@Test
	void killsTheContainerWithoutItsStopCommand() throws Exception {
		ExecutionServices services = plainServices();
		run(services, process -> {
			var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
			assertEquals("READY", output.readLine());

			process.terminate(true);

			assertTrue(process.await(Duration.ofSeconds(10)), "the killed container is still running");
			assertFalse(process.alive());
		});
	}

	@Test
	void aPausedContainerTakesNoCommandUntilItIsThawed() throws Exception {
		run(plainServices(), process -> {
			var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
			assertEquals("READY", output.readLine());

			process.freeze();
			process.input().write("stop\n".getBytes(StandardCharsets.UTF_8));
			process.input().flush();
			assertFalse(process.await(Duration.ofSeconds(2)), "a paused container acted on its stop command");

			process.thaw();
			assertTrue(process.await(Duration.ofSeconds(30)), "the thawed container did not take its stop command");
		});
	}

	@Test
	void aJvmInAContainerAnswersDiagnosticCommandsAndWritesItsHeapToTheWorkspace() throws Exception {
		run(plainServices(), request -> request, (target, process) -> {
			assertEquals("READY", new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8)).readLine());

			var threads = process.diagnose(Duration.ofSeconds(30), "Thread.print");
			assertEquals(0, threads.exitCode(), threads::output);
			assertTrue(threads.output().contains("Full thread dump"), threads::output);

			var heap = process.diagnose(Duration.ofSeconds(30), "GC.heap_dump", "test.hprof");
			assertTrue(heap.output().contains("Heap dump file created"), heap::output);
			try (Stream<Path> files = Files.walk(directory)) {
				Path dump = files.filter(file -> file.endsWith("test.hprof")).findFirst().orElseThrow();
				assertTrue(Files.isReadable(dump), "the test cannot read the heap dump");
			}
			assertTrue(process.alive());
		});
	}

	@Test
	void publishesEachListenerAndNamesItToPeersAtTheProcessAlias() throws Exception {
		run(plainServices(), request -> request.toBuilder().listener("link").build(), (target, process) -> {
			InetSocketAddress published = target.listeners().get("link");
			InetSocketAddress peer = target.peerListeners().get("link");

			assertEquals(target.peerAddress().getHostString(), peer.getHostString());
			assertEquals(25570, peer.getPort());
			// Docker forwards the published port once the container runs, which its readiness line proves.
			assertEquals("READY", new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8)).readLine());
			try (Socket socket = new Socket()) {
				socket.connect(published, 2000);
			}
		});
	}

	@Test
	void runsAContainerImageThatPeersReachByAliasAndTheTestOnItsPublishedPort() throws Exception {
		String redis = System.getProperty("anvil.docker.containerTestImage", "redis:7.2-alpine");
		try (var docker = new DockerEngine();
		     DockerExecutionSession session = new DockerExecutionSession(ExecutionContext.builder().build(), plainServices(), docker,
				     DockerExecutionSettings.builder().image("temurin:21", IMAGE).build())) {
			var request = ProcessRequest.builder().name("redis").workspace(directory.resolve("redis"))
					.image(ContainerImage.builder().image(redis).port(6379).build()).build();
			try (var target = session.prepare(request)) {
				var process = target.start(ImageLaunch.builder().build());
				try {
					var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
					String line;
					while ((line = output.readLine()) != null && !line.contains("Ready to accept connections")) {
						// Waits for Redis's ready line, which the console attached to.
					}
					assertNotNull(line, "Redis did not print its ready line");

					assertEquals(6379, target.peerAddress().getPort());
					assertEquals(target.address(), target.listeners().get("6379"));
					assertEquals("PONG", process.execute(Duration.ofSeconds(30), "redis-cli", "PING").output().trim());
					try (Socket socket = new Socket()) {
						socket.connect(target.address(), 2000);
					}

					process.freeze();
					assertThrows(IllegalStateException.class, () -> process.execute(Duration.ofSeconds(2), "redis-cli", "PING"));
					process.thaw();
				} finally {
					process.terminate(true);
				}
			}
		}
	}

	/**
	 * Redis prints its first lines as soon as it starts, before a slow attach would connect. Each start must still
	 * deliver the very first line, or a readiness line printed that early would be lost.
	 */
	@RepeatedTest(10)
	@Timeout(60)
	void deliversWhatAContainerPrintsTheMomentItStarts() throws Exception {
		String redis = System.getProperty("anvil.docker.containerTestImage", "redis:7.2-alpine");
		try (var docker = new DockerEngine();
		     DockerExecutionSession session = new DockerExecutionSession(ExecutionContext.builder().build(), plainServices(), docker,
				     DockerExecutionSettings.builder().image("temurin:21", IMAGE).build())) {
			var request = ProcessRequest.builder().name("redis").workspace(directory.resolve("redis"))
					.image(ContainerImage.builder().image(redis).port(6379).build()).build();
			try (var target = session.prepare(request)) {
				var process = target.start(ImageLaunch.builder().build());
				try {
					var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
					List<String> lines = new ArrayList<>();
					String line;
					while ((line = output.readLine()) != null) {
						lines.add(line);
						if (line.contains("Ready to accept connections")) break;
					}
					assertNotNull(line, "Redis did not print its ready line: " + lines);
					assertTrue(lines.stream().anyMatch(printed -> printed.contains("Redis is starting")),
							"The lines Redis printed as it started were lost: " + lines);
				} finally {
					process.terminate(true);
				}
			}
		}
	}

	@Test
	@Timeout(120)
	void aWorkerJoinsTheScenariosNetworkAndEndsWithItsSession() throws Exception {
		String redis = System.getProperty("anvil.docker.containerTestImage", "redis:7.2-alpine");
		Path classes = Path.of(PeerWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		Process lingering;
		try (var docker = new DockerEngine();
		     DockerExecutionSession session = new DockerExecutionSession(ExecutionContext.builder().build(), plainServices(), docker,
				     DockerExecutionSettings.builder().image("temurin:21", IMAGE).build())) {
			var request = ProcessRequest.builder().name("redis").workspace(directory.resolve("redis"))
					.image(ContainerImage.builder().image(redis).port(6379).build()).build();
			try (var target = session.prepare(request)) {
				var process = target.start(ImageLaunch.builder().build());
				try {
					var output = new BufferedReader(new InputStreamReader(process.output(), StandardCharsets.UTF_8));
					String line;
					while ((line = output.readLine()) != null && !line.contains("Ready to accept connections")) {
						// Redis answers the worker only once it is ready.
					}
					var launch = JavaMainLaunch.builder()
							.classpathEntry(directory.resolve("missing.jar"))
							.classpathEntry(classes)
							.mainClass(PeerWorker.class.getName())
							.argument(target.peerAddress().getHostString())
							.argument(Integer.toString(target.peerAddress().getPort()))
							.javaVersion(21)
							.build();
					Process worker = session.launch(launch);
					lingering = session.launch(launch);

					worker.getOutputStream().write("PING\n".getBytes(StandardCharsets.UTF_8));
					worker.getOutputStream().flush();
					assertEquals("+PONG", worker.inputReader().readLine());
					assertEquals("asked a peer", worker.errorReader().readLine());
					assertEquals(3, worker.waitFor());
					assertTrue(lingering.isAlive());
				} finally {
					process.terminate(true);
				}
			}
		}

		assertTrue(lingering.waitFor(10, TimeUnit.SECONDS), "the worker outlived its session");
	}

	/**
	 * Sends the line it reads to a peer on its network and prints the peer's answer.
	 */
	public static class PeerWorker {
		public static void main(String[] args) throws Exception {
			String line = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
			try (Socket peer = new Socket(args[0], Integer.parseInt(args[1]))) {
				peer.getOutputStream().write((line + "\r\n").getBytes(StandardCharsets.UTF_8));
				System.out.println(new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8)).readLine());
				System.err.println("asked a peer");
				System.exit(3);
			}
		}
	}

	private ExecutionServices plainServices() {
		RuntimeValidator acceptAnyRuntime = (properties, request) -> { };
		ImageLocks noCoordination = path -> () -> { };

		return ExecutionServices.builder()
				.cacheDirectory(directory)
				.workDirectory(directory)
				.localRuntime(noHostJava())
				.runtimeValidator(acceptAnyRuntime)
				.imageLocks(noCoordination)
				.ports(new PortSelection())
				.build();
	}

	private static LocalRuntimePreparation noHostJava() {
		return (request, source) -> {
			throw new AssertionError("Docker must not acquire host Java");
		};
	}

	/**
	 * Prepares the process fixture in a container, runs the action against its execution and kills what remains.
	 */
	private void run(ExecutionServices services, ProcessAction action) throws Exception {
		run(services, UnaryOperator.identity(), (target, process) -> action.run(process));
	}

	private void run(ExecutionServices services, UnaryOperator<ProcessRequest> change, TargetAction action) throws Exception {
		try (var docker = new DockerEngine()) {
			try (DockerExecutionSession session = new DockerExecutionSession(ExecutionContext.builder().build(), services, docker,
					DockerExecutionSettings.builder().image("temurin:21", IMAGE).build())) {
				Path workspace = directory.resolve("work");
				Files.createDirectories(workspace);
				Path jar = Files.copy(FixtureArtifacts.process(), workspace.resolve("process.jar"));
				var request = ProcessRequest.builder().name("smoke").workspace(workspace)
						.javaSelection(JavaSelection.builder()
								.requirement(JavaRequirement.builder().featureVersion(21).build())
								.build())
						.build();
				try (var target = session.prepare(change.apply(request))) {
					var process = target.start(JavaCommand.builder().jar(jar).memoryMegabytes(256).build());
					try {
						action.run(target, process);
					} finally {
						process.terminate(true);
					}
				}
			}
		}
	}

	private interface ProcessAction {
		void run(ProcessExecution process) throws Exception;
	}

	private interface TargetAction {
		void run(ProcessTarget target, ProcessExecution process) throws Exception;
	}
}
