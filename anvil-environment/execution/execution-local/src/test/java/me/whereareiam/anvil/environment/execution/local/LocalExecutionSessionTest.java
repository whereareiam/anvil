package me.whereareiam.anvil.environment.execution.local;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.local.model.LocalJavaHome;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.network.model.NetworkPolicy;
import me.whereareiam.anvil.api.network.type.NetworkExposure;
import me.whereareiam.anvil.api.network.type.NetworkServerAccess;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.PortReservations;
import me.whereareiam.anvil.environment.execution.api.image.ImageLocks;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.model.ContainerImage;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import me.whereareiam.anvil.environment.execution.local.config.LocalExecutionSettings;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalExecutionSessionTest {
	@TempDir
	Path directory;
	private final RecordingPorts ports = new RecordingPorts();

	@Test
	void resolvesJavaRequirementsIndependentlyForEachProcess() {
		List<ProcessRequest> requests = new ArrayList<>();
		LocalRuntimePreparation runtime = (request, source) -> {
			requests.add(request);
			return Path.of("java-" + request.javaSelection().requirement().distribution());
		};
		JavaRequirement temurin = JavaRequirement.builder().distribution("temurin").featureVersion(21).build();
		JavaRequirement graal = JavaRequirement.builder().distribution("graalvm-community").featureVersion(21).build();
		ProcessRequest first = request("temurin", temurin, null);
		ProcessRequest second = request("graal", graal, null);
		try (ExecutionSession session = new LocalExecutionProvider().open(ExecutionContext.builder().build(), services(runtime))) {
			var a = session.prepare(first);
			var b = session.prepare(second);
			assertNotEquals(a.address(), b.address());
			assertNotEquals(a.agentAddress(), b.agentAddress());
		}
		assertEquals(List.of(first, second), requests);
	}

	@Test
	void releasesTheReservedPortsOfItsProcessesWhenItCloses() {
		List<Integer> reserved = new ArrayList<>();
		try (ExecutionSession session = new LocalExecutionProvider().open(
				ExecutionContext.builder().build(),
				services((request, source) -> Path.of("java"))
		)) {
			var target = session.prepare(request("server", JavaRequirement.builder().featureVersion(21).build(), null));
			reserved.add(target.address().getPort());
			reserved.add(target.agentAddress().getPort());
			assertEquals(List.of(), ports.released);
		}

		assertEquals(reserved, ports.released);
	}

	@Test
	void reservesAPortForEachListenerThatPeersReachAtTheSameAddress() {
		List<Integer> reserved = new ArrayList<>();
		try (ExecutionSession session = new LocalExecutionProvider().open(
				ExecutionContext.builder().build(),
				services((request, source) -> Path.of("java"))
		)) {
			var target = session.prepare(request("proxy", JavaRequirement.builder().featureVersion(21).build(), null)
					.toBuilder().listener("link").build());
			InetSocketAddress link = target.listeners().get("link");
			reserved.add(link.getPort());

			assertEquals(target.peerAddress().getHostString(), link.getHostString());
			assertEquals(Map.of("link", link), target.peerListeners());
			assertNotEquals(target.address().getPort(), link.getPort());
		}

		assertTrue(ports.released.containsAll(reserved));
	}

	@Test
	void refusesAContainerImageWithTheProviderToUseInstead() {
		try (ExecutionSession session = new LocalExecutionProvider().open(
				ExecutionContext.builder().build(),
				services((request, source) -> Path.of("java"))
		)) {
			var image = ProcessRequest.builder().name("redis").workspace(directory.resolve("redis"))
					.image(ContainerImage.builder().image("redis:7.2-alpine").port(6379).build()).build();

			var refused = assertThrows(ProvisioningException.class, () -> session.prepare(image));
			assertTrue(refused.getMessage().contains("executionProviderId(\"docker\")"), refused.getMessage());
		}
	}

	@Test
	void prefersExplicitSourcesThenProviderDefaults() {
		List<JavaSource> sources = new ArrayList<>();
		LocalRuntimePreparation runtime = (request, source) -> {
			sources.add(source);
			return Path.of("selected-java");
		};
		Path fallback = directory.resolve("provider-jdk");
		JavaSource explicit = JavaSource.executable(directory.resolve("explicit/bin/java"));
		var provider = new LocalExecutionProvider(LocalExecutionSettings.builder().javaHome("default:21", fallback).build(), runtime);
		try (ExecutionSession session = provider.open(
				ExecutionContext.builder().build(),
				services((request, source) -> { throw new AssertionError("Override must win"); })
		)) {
			JavaRequirement requirement = JavaRequirement.builder().featureVersion(21).build();
			session.prepare(request("explicit", requirement, explicit));
			session.prepare(request("fallback", requirement, null));
		}
		assertEquals(List.of(explicit, new LocalJavaHome(fallback)), sources);
	}

	@Test
	void rejectsIsolationItCannotEnforceBeforeAcquiringTheRuntime() {
		ExecutionContext context = ExecutionContext.builder()
				.networkPolicy(NetworkPolicy.builder().networkServerAccess(NetworkServerAccess.PROXY_ONLY)
						.backendNetworkExposure(NetworkExposure.PRIVATE).build()).build();
		try (ExecutionSession session = new LocalExecutionProvider().open(context,
				services((request, source) -> { throw new AssertionError("Must reject first"); }))) {
			assertThrows(
					ProvisioningException.class,
					() -> session.prepare(request("server", JavaRequirement.builder().featureVersion(21).build(), null))
			);
		}
	}

	@Test
	void usesTheGroupedNetworkBindingWithoutChangingAgentExposure() {
		var context = ExecutionContext.builder()
				.networkPolicy(NetworkPolicy.builder().bindAddress("127.0.0.2").build())
				.build();
		try (ExecutionSession session = new LocalExecutionProvider().open(context, services((request, source) -> Path.of("java")))) {
			var target = session.prepare(request("server", JavaRequirement.builder().featureVersion(21).build(), null));
			assertEquals("127.0.0.2", target.address().getHostString());
			assertTrue(target.agentAddress().getAddress().isLoopbackAddress());
		}
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void startsProcessesWithALowerPriorityOnlyWhenAsked() throws Exception {
		assertEquals(niceness(ProcessPriority.NORMAL) + 10, niceness(ProcessPriority.LOW));
	}

	/**
	 * Starts a stand-in for the Java executable that reports the niceness it runs with, through POSIX {@code ps},
	 * because only GNU {@code nice} prints the niceness when it is given no command.
	 */
	private int niceness(ProcessPriority priority) throws Exception {
		Path executable = Files.createDirectories(directory.resolve(priority.name())).resolve("java");
		Path report = executable.resolveSibling("niceness");
		Files.writeString(executable, "#!/bin/sh\nps -o nice= -p $$ > '" + report + "'\n");
		assertTrue(executable.toFile().setExecutable(true));

		var context = ExecutionContext.builder().processPriority(priority).build();
		try (ExecutionSession session = new LocalExecutionProvider().open(context, services((request, source) -> executable))) {
			var target = session.prepare(request(priority.name(), JavaRequirement.builder().featureVersion(21).build(), null));
			var process = target.start(JavaCommand.builder().jar(directory.resolve("server.jar")).memoryMegabytes(64).build());
			assertTrue(process.await(Duration.ofSeconds(10)));
		}

		return Integer.parseInt(Files.readString(report).strip());
	}

	@Test
	void endsAWorkerThatStillRunsWhenItCloses() throws Exception {
		ExecutionSession session = new LocalExecutionProvider().open(ExecutionContext.builder().build(),
				services((request, source) -> { throw new AssertionError("A worker runs on the engine's own Java"); }));
		var launch = JavaMainLaunch.builder()
				.classpathEntry(Path.of(WaitingWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI()))
				.mainClass(WaitingWorker.class.getName())
				.build();
		Process worker = session.launch(launch);
		assertTrue(worker.isAlive());

		session.close();

		assertTrue(worker.waitFor(10, TimeUnit.SECONDS));
		assertThrows(IllegalStateException.class, () -> session.launch(launch));
	}

	/**
	 * Stays alive until its caller closes stdin.
	 */
	public static class WaitingWorker {
		public static void main(String[] args) throws IOException {
			System.in.read();
		}
	}

	private ExecutionServices services(LocalRuntimePreparation runtime) {
		RuntimeValidator noImageInspection = (properties, requirement) -> {
			throw new AssertionError("Local execution must not inspect images");
		};
		ImageLocks noImageAccess = path -> {
			throw new AssertionError("Local execution must not access images");
		};

		return ExecutionServices.builder()
				.cacheDirectory(directory)
				.workDirectory(directory)
				.localRuntime(runtime)
				.runtimeValidator(noImageInspection)
				.imageLocks(noImageAccess)
				.ports(ports)
				.build();
	}

	private ProcessRequest request(String name, JavaRequirement requirement, JavaSource source) {
		return ProcessRequest.builder()
				.name(name)
				.workspace(directory.resolve(name))
				.javaSelection(JavaSelection.builder().requirement(requirement).source(source).build())
				.build();
	}

	/**
	 * Hands out increasing ports and records the ones a session gives back.
	 */
	private static final class RecordingPorts implements PortReservations {
		private final List<Integer> released = new ArrayList<>();
		private int next = 25000;

		@Override
		public int reserve(@NotNull String bindAddress) {
			return next++;
		}

		@Override
		public void release(int port) {
			released.add(port);
		}
	}
}
