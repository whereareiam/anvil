package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.network.model.NetworkPolicy;
import me.whereareiam.anvil.api.network.type.NetworkExposure;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.api.model.PlatformRequest;
import me.whereareiam.anvil.platform.api.model.ProcessPlan;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultPlatformPlannerTest {
	private static final URL VERSION_DATA = DefaultPlatformPlannerTest.class.getResource("test-versions.toml");

	@TempDir
	Path directory;

	@Test
	void resolvesNamedInputsDuringPlanningAndDefersProvisioningUntilEndpointsExist() throws Exception {
		Path jar = Files.writeString(directory.resolve("server.jar"), "fixture");
		List<String> calls = new ArrayList<>();
		List<PlatformContext> contexts = new ArrayList<>();
		PlatformProvider provider = new TestPlatform() {
			@Override
			public void validateDistribution(@NotNull MinecraftProcess process) {
				assertEquals(jar, process.distribution().localJar());
				calls.add("validate");
			}

			@Override
			public @NotNull Path executable(
					@NotNull MinecraftProcess process,
					@NotNull Path local,
					@NotNull PlatformContext context
			) {
				calls.add("executable");
				contexts.add(context);
				return local;
			}

			@Override
			public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
				calls.add("configure");
				contexts.add(context);
			}
		};
		PlatformArtifactSource artifacts = new TestPlatformArtifactSource();
		EngineOptions options = EngineOptions.builder().cacheDirectory(directory.resolve("cache"))
				.eulaAccepted(true).artifact("server", jar).build();
		DefaultPlatformPlanner planner = planner(options, provider, artifacts);
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.artifact("server")).minecraftVersion("1.21.11").build();
		AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("server").server(server).build();

		PlatformPlan plan = planner.plan(scenario);

		assertEquals(List.of("validate"), calls);
		assertTrue(server.distribution().isArtifact(), "Planning must preserve the caller's declarations");
		ProcessPlan process = plan.processes().get("server");
		assertEquals(jar, process.declaration().distribution().localJar());
		PlatformRequest request = request(plan);

		assertEquals(jar, planner.resolve(process, request));
		planner.configure(process, request);

		assertEquals(List.of("validate", "executable", "configure"), calls);
		for (PlatformContext context : contexts) {
			assertSame(artifacts, context.artifactSource());
			assertSame(process.forwarding(), context.forwarding());
			assertSame(plan.scenario(), context.scenario());
			assertEquals(request.processAddresses(), context.processAddresses());
			assertEquals(request.bindAddress(), context.bindAddress());
			assertEquals(request.port(), context.port());
			assertEquals(request.workDirectory(), context.workDirectory());
			assertEquals(request.workspaceGroupDirectory(), context.workspaceGroupDirectory());
			assertTrue(context.eulaAccepted());
		}
	}

	@Test
	void launchesTheWorkbenchCopyOfALocalJar() throws Exception {
		Path jar = Files.writeString(directory.resolve("server.jar"), "fixture");
		Path copy = directory.resolve("workbench/server.jar");
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource().stored(jar, copy);

		Path launched = launched(Distribution.local(directory.resolve("build/../server.jar")), new TestPlatform(), artifacts);

		assertEquals(copy, launched);
		assertEquals(List.of(new TestPlatformArtifactSource.Store(jar)), artifacts.requests());
	}

	@Test
	void downloadsTheBuildThePlatformLocates() throws Exception {
		URI address = URI.create("https://example.org/builds/1/server.jar");
		Path destination = directory.resolve("cache/1/server.jar");
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource().artifact(address, "fixture");
		PlatformProvider provider = new TestPlatform() {
			@Override
			public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
				return RemoteDistribution.builder().uri(address).destination(destination).description("test").build();
			}
		};

		assertEquals(destination, launched(Distribution.remote("1.21.11", "1"), provider, artifacts));
		assertEquals(List.of(new TestPlatformArtifactSource.Obtain(address, destination, null)), artifacts.requests());
	}

	@Test
	void launchesWhatThePlatformMakesOfTheJar() throws Exception {
		Path installer = Files.writeString(directory.resolve("installer.jar"), "fixture");
		Path installed = directory.resolve("cache/server.jar");
		PlatformProvider provider = new TestPlatform() {
			@Override
			public @NotNull Path executable(@NotNull MinecraftProcess process, @NotNull Path jar, @NotNull PlatformContext context) {
				assertEquals(installer, jar);
				return installed;
			}
		};

		assertEquals(installed, launched(Distribution.local(installer), provider, new TestPlatformArtifactSource()));
	}

	@Test
	void resolvesJavaPrecedenceAndProcessTopologyBeforeExecution() {
		var engineJava = JavaRequirement.builder().featureVersion(21).build();
		var scenarioJava = JavaRequirement.builder().featureVersion(25).build();
		var processJava = JavaRequirement.builder().featureVersion(17).build();
		var engineSource = JavaSource.home(directory.resolve("engine-java"));
		var scenarioSource = JavaSource.home(directory.resolve("scenario-java"));
		var processSource = JavaSource.home(directory.resolve("process-java"));
		var options = EngineOptions.builder()
				.javaSelection(JavaSelection.builder().requirement(engineJava).source(engineSource).build())
				.build();
		var planner = policyPlanner(options);
		var inherited = MinecraftServer.builder().name("inherited").platform("test")
				.distribution(Distribution.remote("1.21.11", "1")).build();
		var overridden = inherited.toBuilder()
				.name("overridden")
				.javaSelection(JavaSelection.builder().requirement(processJava).source(processSource).build())
				.build();
		var proxy = MinecraftProxy.builder().name("proxy").platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.server("inherited").server("overridden").defaultServer("inherited").build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("proxy")
				.server(inherited).server(overridden).proxy(proxy)
				.networkPolicy(NetworkPolicy.builder().backendNetworkExposure(NetworkExposure.PRIVATE).build()).build();

		var enginePlan = planner.plan(scenario).processes();
		assertEquals(engineJava, enginePlan.get("inherited").javaSelection().requirement());
		assertSame(engineSource, enginePlan.get("inherited").javaSelection().source());
		var scenarioPlan = planner.plan(scenario.toBuilder()
						.javaSelection(JavaSelection.builder().requirement(scenarioJava).source(scenarioSource).build())
						.build())
				.processes();
		assertEquals(scenarioJava, scenarioPlan.get("inherited").javaSelection().requirement());
		assertSame(scenarioSource, scenarioPlan.get("inherited").javaSelection().source());
		assertEquals(processJava, scenarioPlan.get("overridden").javaSelection().requirement());
		assertSame(processSource, scenarioPlan.get("overridden").javaSelection().source());
		assertTrue(scenarioPlan.get("proxy").proxy());
		assertTrue(scenarioPlan.get("proxy").publishGame());
		assertEquals(List.of("inherited", "overridden"), scenarioPlan.get("proxy").dependencies());
		assertFalse(scenarioPlan.get("inherited").proxy());
		assertFalse(scenarioPlan.get("inherited").publishGame());
		assertTrue(scenarioPlan.get("inherited").dependencies().isEmpty());
		assertNull(inherited.javaSelection().requirement(), "Planning must preserve the caller's declarations");
		assertNull(inherited.javaSelection().source());

		var direct = scenario.toBuilder().clearProxies().entrypoint("inherited")
				.networkPolicy(NetworkPolicy.builder().build()).build();
		var directPlan = policyPlanner(EngineOptions.builder().build()).plan(direct).processes().get("inherited");
		assertTrue(directPlan.publishGame());
		assertNull(directPlan.javaSelection().source(), "Execution may select its own source when none is declared");
	}

	@Test
	void completesSourceOnlyEngineSelectionAndPreservesIndependentOverrides() {
		var engineSource = JavaSource.home(directory.resolve("engine-java"));
		var options = EngineOptions.builder()
				.javaSelection(JavaSelection.builder().source(engineSource).build())
				.build();
		var process = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.remote("1.21.11", "1")).build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(process).build();
		var planner = policyPlanner(options);

		var inherited = planner.plan(scenario).processes().get("server").javaSelection();
		assertNotNull(inherited.requirement());
		assertEquals(21, inherited.requirement().featureVersion(), "Planning selects the platform's preferred LTS");
		assertSame(engineSource, inherited.source());

		var scenarioRequirement = JavaRequirement.builder().featureVersion(25).build();
		var processSource = JavaSource.home(directory.resolve("process-java"));
		var configured = scenario.toBuilder()
				.javaSelection(JavaSelection.builder().requirement(scenarioRequirement).build())
				.clearServers()
				.server(process.toBuilder().javaSelection(JavaSelection.builder().source(processSource).build()).build())
				.build();
		var effective = planner.plan(configured).processes().get("server").javaSelection();
		assertEquals(scenarioRequirement, effective.requirement());
		assertSame(processSource, effective.source());
		assertNull(options.javaSelection().requirement());
	}

	@Test
	void refusesASessionServerOnAPlatformThatCannotBeRedirected() {
		var process = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.sessionServer(URI.create("http://127.0.0.1:25580/session/minecraft"))
				.build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(process).build();

		PlatformException refused = assertThrows(PlatformException.class,
				() -> policyPlanner(EngineOptions.builder().build()).plan(scenario));
		assertTrue(refused.getMessage().contains("'test' cannot verify logins against another session server"),
				refused.getMessage());
	}

	@Test
	void installsAPlatformsJavaAgentsAndStartsTheServerWithThem() throws Exception {
		Path jar = Files.writeString(directory.resolve("startup.jar"), "fixture");
		PlatformAgentDescriptor agent = PlatformAgentDescriptor.builder()
				.entrypointClassName("test.Startup").target(Path.of("agents", "startup.jar")).build();
		PlatformProvider provider = new TestPlatform() {
			@Override
			public @NotNull List<PlatformAgentDescriptor> javaAgents(@NotNull MinecraftProcess process) {
				return process.name().equals("old") ? List.of(agent) : List.of();
			}
		};
		var planner = new DefaultPlatformPlanner(EngineOptions.builder().build(), Map.of("test", provider),
				new TestPlatformArtifactSource(), requested -> {
			assertSame(agent, requested);
			return jar;
		}, source -> OptionalInt.empty());
		MinecraftServer old = MinecraftServer.builder().name("old").platform("test")
				.distribution(Distribution.remote("1.21.11", "1")).jvmArgument("-Ddeclared=true").build();
		AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("old")
				.server(old).server(old.toBuilder().name("new").build()).build();

		Map<String, ProcessPlan> processes = planner.plan(scenario).processes();

		assertEquals(List.of("-javaagent:agents/startup.jar", "-Ddeclared=true"), processes.get("old").jvmArguments());
		WorkspaceAsset installed = processes.get("old").workspace().assets().getFirst();
		assertEquals(jar, installed.source().path());
		assertEquals(agent.target(), installed.target());
		assertEquals(List.of("-Ddeclared=true"), processes.get("new").jvmArguments());
		assertTrue(processes.get("new").workspace().assets().isEmpty());
	}

	private DefaultPlatformPlanner policyPlanner(EngineOptions options) {
		return planner(options, new TestPlatform(), new TestPlatformArtifactSource());
	}

	private DefaultPlatformPlanner planner(EngineOptions options, PlatformProvider provider, PlatformArtifactSource artifacts) {
		return new DefaultPlatformPlanner(options, Map.of("test", provider), artifacts,
				entrypoint -> { throw new AssertionError("No agent is requested"); }, source -> OptionalInt.empty());
	}

	/**
	 * Plans a server of this distribution and returns the JAR its preparation launches.
	 */
	private Path launched(Distribution distribution, PlatformProvider provider, PlatformArtifactSource artifacts) throws IOException {
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(distribution).minecraftVersion("1.21.11").build();
		AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("server").server(server).build();
		DefaultPlatformPlanner planner = planner(EngineOptions.builder().build(), provider, artifacts);
		PlatformPlan plan = planner.plan(scenario);

		return planner.resolve(plan.processes().get("server"), request(plan));
	}

	private PlatformRequest request(PlatformPlan plan) {
		Path work = directory.resolve("work/server");

		return PlatformRequest.builder().scenario(plan.scenario())
				.workDirectory(work).workspaceGroupDirectory(work.getParent())
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.cacheDirectory(directory.resolve("cache"))
				.bindAddress("0.0.0.0").port(25565)
				.processAddress("server", InetSocketAddress.createUnresolved("server-container", 25565)).build();
	}

	/**
	 * A platform that fails the test when it is asked to provision anything; a test overrides what it expects.
	 */
	private static class TestPlatform implements PlatformProvider {
		@Override
		public @NotNull String id() {
			return "test";
		}

		@Override
		public @NotNull Class<? extends MinecraftProcess> configurationType() {
			return MinecraftProcess.class;
		}

		@Override
		public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
			throw new AssertionError("Unexpected request for a remote build of '" + process.name() + "'");
		}

		@Override
		public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
			throw new AssertionError("Unexpected configuration of '" + process.name() + "'");
		}

		@Override
		public @NotNull Pattern readinessPattern() {
			return Pattern.compile("READY");
		}

		@Override
		public @NotNull URL versionData() {
			return VERSION_DATA;
		}
	}
}
