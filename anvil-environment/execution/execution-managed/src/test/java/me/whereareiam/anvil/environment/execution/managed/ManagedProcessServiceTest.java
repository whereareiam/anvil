package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ProcessGroup;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.model.ImageLaunch;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagedProcessServiceTest {
	@TempDir
	Path directory;

	@Test
	void allocatesCompleteTopologyBeforePreparationAndStartsDependenciesBeforeDependents() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		var plan = fixture.plan(fixture.spec("proxy", true, "server"), fixture.spec("server", false));
		var group = fixture.service().start(plan, fixture.preparation);
		assertEquals(Set.of("server", "proxy"), fixture.preparation.observedPeers.get("proxy").keySet());
		assertTrue(fixture.calls.indexOf("target:server") < fixture.calls.indexOf("prepare:proxy"));
		assertTrue(fixture.calls.indexOf("prepare:server") < fixture.calls.indexOf("configure:proxy:1"));
		assertTrue(fixture.calls.indexOf("configure:server:1") < fixture.calls.indexOf("start:server"));
		assertTrue(fixture.calls.indexOf("attach:server:1") < fixture.calls.indexOf("configure:proxy:1"));
		group.finish(true);
		group.finish(true);
		assertTrue(fixture.calls.indexOf("stop:proxy") < fixture.calls.indexOf("stop:server"));
		assertEquals(List.of("target-close:proxy", "target-close:server", "session-close",
				"prepared-finish:proxy:true", "prepared-finish:server:true", "finish:true"),
				fixture.calls.subList(fixture.calls.indexOf("target-close:proxy"), fixture.calls.size()));
	}

	@Test
	void suppliesRunningPeersToPreparationWithoutStartingOrStoppingThem() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		InetSocketAddress lobby = new InetSocketAddress("127.0.0.1", 25001);
		var plan = fixture.plan(fixture.spec("proxy", true)).toBuilder().peer("lobby", lobby).build();

		var group = fixture.service().start(plan, fixture.preparation);

		assertEquals(Set.of("lobby", "proxy"), fixture.preparation.observedPeers.get("proxy").keySet());
		assertEquals(lobby, fixture.preparation.observedPeers.get("proxy").get("lobby"));
		group.finish(true);
		assertTrue(fixture.calls.stream().noneMatch(call -> call.endsWith(":lobby")), fixture.calls.toString());
	}

	@Test
	void launchesWorkersInThePlansOwnSessionWhichReachEveryProcessFromThere() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		InetSocketAddress lobby = new InetSocketAddress("127.0.0.1", 25001);
		var plan = fixture.plan(fixture.spec("server", false), fixture.container("redis", "other"))
				.toBuilder().peer("lobby", lobby).build();
		var launch = JavaMainLaunch.builder().mainClass("example.Worker").build();

		var group = fixture.service().prepare(plan, fixture.preparation, null);
		assertThrows(IOException.class, () -> group.launch(launch));
		assertTrue(fixture.calls.contains("launch:fixture"), fixture.calls.toString());

		assertEquals(fixture.targets.get("server").peerAddress(), group.workerAddress("server"));
		assertEquals(fixture.targets.get("redis").address(), group.workerAddress("redis"),
				"Another environment is reached through the host");
		assertEquals(lobby, group.workerAddress("lobby"));
		assertThrows(NoSuchElementException.class, () -> group.workerAddress("missing"));
		group.finish(true);
	}

	@Test
	void launchesWorkersForAPlanWithoutProcesses() {
		ExecutionFixture fixture = new ExecutionFixture(directory);

		var group = fixture.service().prepare(fixture.plan(), fixture.preparation, null);
		assertThrows(IOException.class, () -> group.launch(JavaMainLaunch.builder().mainClass("example.Worker").build()));
		group.finish(true);

		assertTrue(fixture.calls.contains("session-close"), fixture.calls.toString());
	}

	@Test
	void rejectsAProcessThatIsBothPlannedAndARunningPeer() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		var plan = fixture.plan(fixture.spec("server", false)).toBuilder()
				.peer("server", new InetSocketAddress("127.0.0.1", 25001)).build();

		assertThrows(IllegalArgumentException.class, () -> fixture.service().start(plan, fixture.preparation));
		assertTrue(fixture.calls.isEmpty());
	}

	@Test
	void stopsProcessesThatStartedTogetherAtOnceAndBeforeTheirDependencies() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		CyclicBarrier together = new CyclicBarrier(2);
		fixture.beforeStop = name -> {
			if (name.equals("proxy")) return;

			try {
				together.await(5, TimeUnit.SECONDS);
			} catch (Exception alone) {
				throw new IllegalStateException(name + " was stopped while the other server was not", alone);
			}
		};
		var plan = fixture.plan(
				fixture.spec("proxy", true, "first", "second"),
				fixture.spec("first", false),
				fixture.spec("second", false)
		);
		var group = fixture.service().start(plan, fixture.preparation);

		group.finish(true);

		assertTrue(fixture.calls.indexOf("stop:proxy") < fixture.calls.indexOf("stop:first"));
		assertTrue(fixture.calls.indexOf("stop:proxy") < fixture.calls.indexOf("stop:second"));
	}

	@Test
	void reportsWhetherTheSelectedProviderPreservesClientAddresses() {
		ManagedProcessService service = new ExecutionFixture(directory).service();

		assertTrue(service.preservesClientAddress("fixture"));
		assertTrue(service.connectsEnvironments("fixture"));
		var unknown = assertThrows(IllegalArgumentException.class, () -> service.preservesClientAddress("docker"));
		assertEquals("No execution provider 'docker'. Available: [fixture, other]", unknown.getMessage());
	}

	@Test
	void releasesAllocatedTargetsWhenLaterAllocationFailsAndPreservesCleanupFailures() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		fixture.failingTarget = "proxy";
		fixture.targetCleanupFailure = new IllegalStateException("target cleanup");
		fixture.sessionCleanupFailure = new IllegalStateException("session cleanup");
		var plan = fixture.plan(fixture.spec("server", false), fixture.spec("proxy", true, "server"));
		assertSame(fixture.failure, assertThrows(IllegalStateException.class, () -> fixture.service().start(plan, fixture.preparation)));
		assertEquals(
				List.of("open", "session-open", "target:server", "target:proxy", "target-close:server", "session-close", "finish:false"),
				fixture.calls
		);
		assertSame(fixture.targetCleanupFailure, fixture.failure.getSuppressed()[0]);
		assertSame(fixture.sessionCleanupFailure, fixture.targetCleanupFailure.getSuppressed()[0]);
	}

	@Test
	void finalizesOnlyTransferredPreparationsAfterPreparationFails() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		fixture.failingPreparation = "proxy";
		var plan = fixture.plan(fixture.spec("server", false), fixture.spec("proxy", true, "server"));
		assertSame(fixture.failure, assertThrows(IllegalStateException.class, () -> fixture.service().start(plan, fixture.preparation)));
		assertFalse(fixture.calls.stream().anyMatch(call -> call.startsWith("configure:")));
		assertTrue(fixture.calls.contains("prepared-finish:server:false"));
		assertFalse(fixture.calls.contains("prepared-finish:proxy:false"));
		assertEquals("finish:false", fixture.calls.getLast());
	}

	@Test
	void rollsBackStartedDependenciesWhenDependentLaunchCreationFails() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		fixture.failingConfiguration = "proxy";
		var plan = fixture.plan(fixture.spec("server", false), fixture.spec("proxy", true, "server"));
		assertSame(fixture.failure, assertThrows(IllegalStateException.class, () -> fixture.service().start(plan, fixture.preparation)));
		assertTrue(fixture.calls.contains("detach:server:1"));
		assertTrue(fixture.calls.containsAll(List.of("attach:server:1", "stop:server")));
		assertFalse(fixture.calls.contains("start:proxy"));
		assertFalse(fixture.calls.contains("detach:proxy:1"));
		assertTrue(fixture.calls.contains("prepared-finish:proxy:false"));
		assertEquals("finish:false", fixture.calls.getLast());
	}

	@Test
	void rollsBackReadyProcessesWhenTheirAttachmentFails() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		fixture.failingAttachment = "server";
		var plan = fixture.plan(fixture.spec("server", false), fixture.spec("proxy", true, "server"));
		var failure = assertThrows(ProcessException.class, () -> fixture.service().start(plan, fixture.preparation));
		assertSame(fixture.failure, failure.getCause());
		assertEquals("server", failure.processName());
		assertTrue(failure.getMessage().startsWith("Process 'server' became ready, but attaching to it failed: requested failure"),
				failure.getMessage());
		assertTrue(failure.getMessage().contains("\nLast output:\n"), "The output records why the agent is absent");
		assertTrue(fixture.calls.containsAll(List.of("detach:server:1", "stop:server")));
		assertFalse(fixture.calls.contains("configure:proxy:1"));
		assertFalse(fixture.calls.contains("start:proxy"));
		assertEquals("finish:false", fixture.calls.getLast());
	}

	@Test
	void attemptsAllCleanupAndPropagatesUnsuccessfulFinalization() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		var plan = fixture.plan(fixture.spec("server", false), fixture.spec("proxy", true, "server"));
		var group = fixture.service().start(plan, fixture.preparation);
		fixture.attachmentCleanupFailure = new IllegalStateException("attachment cleanup");
		fixture.targetCleanupFailure = new IllegalStateException("target cleanup");
		assertSame(fixture.attachmentCleanupFailure, assertThrows(IllegalStateException.class, () -> group.finish(true)));
		assertTrue(fixture.calls.containsAll(List.of("stop:server", "stop:proxy", "session-close",
				"prepared-finish:server:false", "prepared-finish:proxy:false", "finish:false")));
	}

	@Test
	void rejectsMissingOrCyclicDependenciesBeforeOpeningPreparation() {
		ExecutionFixture fixture = new ExecutionFixture(directory);
		var unknown = fixture.plan(fixture.spec("server", false, "missing"));
		assertThrows(IllegalArgumentException.class, () -> fixture.service().start(unknown, fixture.preparation));
		var cyclic = fixture.plan(fixture.spec("first", false, "second"), fixture.spec("second", false, "first"));
		assertThrows(IllegalArgumentException.class, () -> fixture.service().start(cyclic, fixture.preparation));
		assertTrue(fixture.calls.isEmpty());
	}

	@Nested
	class Preparation {
		@Test
		void preparesWholeTopologyThenStartsOnlySelectedGenerationsAndRetainsTheirInputs() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			List<RunningProcess> observed = new ArrayList<>();
			AtomicReference<ProcessGroup> exposed = new AtomicReference<>();
			var plan = fixture.plan(fixture.spec("proxy", true, "lobby", "game"),
					fixture.spec("lobby", false), fixture.spec("game", false));
			ProcessGroup group = fixture.service().prepare(plan, fixture.preparation, process -> {
				assertEquals(ProcessState.CREATED, process.state());
				assertTrue(process.console().watchFromStart().read(10).lines().isEmpty());
				assertSame(process, exposed.get().get(process.name()));
				observed.add(process);
			});
			exposed.set(group);
			try (group) {
				assertTrue(group.all().isEmpty());
				assertThrows(IllegalStateException.class, () -> group.get("lobby"));
				assertEquals(Set.of("proxy", "lobby", "game"), fixture.preparation.observedPeers.get("proxy").keySet());
				assertTrue(fixture.calls.stream()
						.noneMatch(call -> call.startsWith("configure:") || call.startsWith("start:") || call.startsWith("attach:")));
				group.stop("proxy");
				RunningProcess first = group.start("proxy");
				assertSame(first, group.start("proxy"));
				assertEquals(List.of("configure:proxy:1"), fixture.calls.stream()
						.filter(call -> call.startsWith("configure:")).toList());
				assertEquals(List.of("proxy"), group.all().stream().map(RunningProcess::name).toList());
				group.stop("proxy");
				assertEquals(ProcessState.STOPPED, first.state());
				RunningProcess next = group.start("proxy");
				assertNotSame(first, next);
				assertEquals(first.address(), next.address());
				assertSame(first.files(), next.files(), "Every generation of a process shares its workspace files");
				assertEquals(1, fixture.calls.stream().filter("prepare:proxy"::equals).count());
				assertEquals(List.of("1", "2"), fixture.targets.get("proxy").commands.stream()
						.map(command -> command.environment().get("GENERATION")).toList());
				group.startAll();
				assertEquals(3, group.all().size());
				assertSame(next, group.proxy("proxy"));
				assertEquals(4, observed.size());
			}
			assertEquals("finish:true", fixture.calls.getLast());
		}

		@Test
		void namesEveryProcessesListenersToEachPreparationAndToItsRunningProcess() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(fixture.plan(fixture.spec("proxy", true, "lobby"), fixture.spec("lobby", false)),
					fixture.preparation, null);
			try (group) {
				var lobbyAddresses = fixture.preparation.observedAddresses.get("lobby");
				assertEquals("127.0.0.1:25570", lobbyAddresses.resolve("${anvil.process.proxy.host}:${anvil.process.proxy.listener.link}"));
				assertEquals(
						30000 + fixture.targets.get("proxy").index,
						Integer.parseInt(lobbyAddresses.resolve("${anvil.process.proxy.port}"))
				);

				group.startAll();
				assertEquals(fixture.targets.get("proxy").listeners().get("link"), group.get("proxy").listener("link"));
				assertThrows(IllegalArgumentException.class, () -> group.get("proxy").listener("missing"));
			}
		}

		@Test
		void runsAContainerWithItsOwnExecutionProviderAndNamesItsHostAddressToTheOthers() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(fixture.plan(fixture.container("redis", "other"), fixture.spec("server", false, "redis")),
					fixture.preparation, null);
			try (group) {
				int redis = fixture.targets.get("redis").index;
				assertEquals("127.0.0.1:" + (20000 + redis), fixture.preparation.observedAddresses.get("server")
						.resolve("${anvil.process.redis.host}:${anvil.process.redis.port}"));
				assertEquals("127.0.0.1:" + (30000 + redis), fixture.preparation.observedAddresses.get("redis")
						.resolve("${anvil.process.redis.host}:${anvil.process.redis.port}"));

				group.startAll();
				RunningContainer container = group.container("redis");
				assertEquals(List.of(container), List.copyOf(group.containers()));
				assertInstanceOf(ImageLaunch.class, fixture.targets.get("redis").launches.getFirst());
				assertThrows(IllegalArgumentException.class, () -> group.container("server"));
				assertTrue(fixture.calls.indexOf("start:redis") < fixture.calls.indexOf("start:server"));
			}

			assertTrue(fixture.calls.containsAll(List.of("session-open:other", "session-close:other", "session-open", "session-close")));
		}

		@Test
		void freezingSuspendsTheRunningGenerationAndStoppingThawsItFirst() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, null);
			try (group) {
				assertThrows(IllegalStateException.class, () -> group.freeze("server"));

				RunningProcess server = group.start("server");
				group.freeze("server");
				group.freeze("server");
				assertTrue(server.frozen());

				group.stop("server");
				assertFalse(server.frozen());
			}

			List<String> calls = fixture.calls.stream().filter(call -> call.matches("(freeze|thaw|stop):server")).toList();
			assertEquals(List.of("freeze:server", "thaw:server", "stop:server"), calls);
		}

		@Test
		void dumpsARunningServerAndRefusesWhatCannotBeDumped() throws IOException {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(
					fixture.plan(fixture.spec("server", false), fixture.container("redis", "fixture")), fixture.preparation, null);
			try (group) {
				assertThrows(IllegalStateException.class, () -> group.dump("server", DumpKind.THREADS));
				group.startAll();
				assertThrows(UnsupportedOperationException.class, () -> group.dump("redis", DumpKind.THREADS));

				String file = group.dump("server", DumpKind.THREADS);
				assertEquals("Thread.print -l", group.get("server").files().read(file));
			}
			assertTrue(fixture.calls.contains("diagnose:server"));
		}

		@Test
		void launchFailureIsDeferredToSelectedStartAndRetainsInputsForRetry() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			fixture.failingConfiguration = "server";
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, null);
			try (group) {
				assertTrue(group.all().isEmpty());
				assertSame(fixture.failure, assertThrows(IllegalStateException.class, () -> group.start("server")));
				assertTrue(group.all().isEmpty());
				assertFalse(fixture.calls.contains("start:server"));
				assertFalse(fixture.calls.contains("prepared-finish:server:false"));

				fixture.failingConfiguration = null;
				assertEquals(ProcessState.READY, group.start("server").state());
				assertEquals(1, fixture.calls.stream().filter("prepare:server"::equals).count());
				assertEquals("2", fixture.targets.get("server").commands.getFirst().environment().get("GENERATION"));
			}
			assertFalse(fixture.calls.contains("detach:server:1"));
			assertEquals(1, fixture.calls.stream().filter("detach:server:2"::equals).count());
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		void rejectedObserverPreventsJvmStartClosesItsConsoleAndPreservesFailureOutcome() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			AtomicReference<RunningProcess> observed = new AtomicReference<>();
			IllegalArgumentException rejected = new IllegalArgumentException("Observation rejected");
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, process -> {
				observed.set(process);
				throw rejected;
			});
			assertSame(rejected, assertThrows(IllegalArgumentException.class, () -> group.start("server")));
			assertFalse(fixture.calls.contains("start:server"));
			assertEquals(ProcessState.STOPPED, observed.get().state());
			assertTrue(observed.get().console().watchFromStart().read(10).closed());
			group.finish(true);
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		@Timeout(10)
		void observerCannotFinishTheGroupOrChangeProcessesFromInsideTheStart() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			AtomicReference<ProcessGroup> owner = new AtomicReference<>();
			List<Throwable> rejected = new ArrayList<>();
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, process -> {
				for (Runnable action : List.<Runnable>of(() -> owner.get().stop("server"), () -> owner.get().finish(false))) {
					try {
						action.run();
					} catch (IllegalStateException failure) {
						rejected.add(failure);
					}
				}
				throw new IllegalStateException("Observation aborted");
			});
			owner.set(group);

			assertThrows(IllegalStateException.class, () -> group.start("server"));
			assertEquals(2, rejected.size());
			assertFalse(fixture.calls.contains("start:server"));
			group.finish(true);
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		@Timeout(10)
		void finishingFromAnotherThreadCancelsAStartThatIsWaitingForReadiness() throws Exception {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			fixture.silent.add("server");
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, null);

			try (var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
				var start = tasks.submit(() -> group.start("server"));
				while (!fixture.calls.contains("start:server")) Thread.onSpinWait();

				long began = System.nanoTime();
				group.finish(false);
				// The fixture's startup timeout is three seconds; cancellation must not wait for it.
				assertTrue(Duration.ofNanos(System.nanoTime() - began).compareTo(Duration.ofSeconds(2)) < 0);

				var failure = assertThrows(ExecutionException.class, () -> start.get(5, TimeUnit.SECONDS));
				assertTrue(failure.getCause().getMessage().contains("cancelled"), failure.getCause().getMessage());
			}
			assertTrue(fixture.calls.contains("stop:server"));
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		void failureDuringShutdownPreventsSuccessfulProcessAndScenarioFinalization() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(
					fixture.plan(fixture.spec("first", false), fixture.spec("second", false)),
					fixture.preparation,
					null
			);
			group.startAll();
			fixture.beforeDetach = () -> fixture.targets.get("second").current.terminate(true);
			group.finish(true);
			assertTrue(fixture.calls.contains("prepared-finish:first:false"));
			assertTrue(fixture.calls.contains("prepared-finish:second:false"));
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		void replacingAnUnexpectedlyExitedGenerationRetainsItsFailureOutcome() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, null);
			RunningProcess first = group.start("server");
			fixture.targets.get("server").current.terminate(true);
			assertEquals(ProcessState.FAILED, first.state());
			group.stop("server");
			RunningProcess replacement = group.start("server");
			assertNotNull(first.executionId());
			assertNotEquals(first.executionId(), replacement.executionId());
			assertEquals(ProcessState.READY, replacement.state());
			group.finish(true);
			assertTrue(fixture.calls.contains("prepared-finish:server:false"));
			assertEquals("finish:false", fixture.calls.getLast());
		}

		@Test
		void closingUnstartedPreparationReleasesInputsWithoutCreatingLaunches() {
			ExecutionFixture fixture = new ExecutionFixture(directory);
			var group = fixture.service().prepare(fixture.plan(fixture.spec("server", false)), fixture.preparation, null);
			group.finish(true);
			group.finish(true);
			assertTrue(fixture.calls.stream().noneMatch(call -> call.startsWith("configure:")
					|| call.startsWith("start:") || call.startsWith("detach:")));
			assertEquals(1, fixture.calls.stream().filter("prepared-finish:server:true"::equals).count());
			assertEquals("finish:true", fixture.calls.getLast());
			assertThrows(IllegalStateException.class, () -> group.start("server"));
		}
	}
}
