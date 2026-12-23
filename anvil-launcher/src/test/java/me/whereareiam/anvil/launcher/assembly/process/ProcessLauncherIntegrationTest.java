package me.whereareiam.anvil.launcher.assembly.process;

import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.ScenarioAgentDirectory;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.model.ContainerProcess;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.engine.config.EngineDefaults;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.ImageLaunch;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.model.ProcessLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.environment.execution.local.LocalExecutionProvider;
import me.whereareiam.anvil.environment.execution.local.process.LocalProcess;
import me.whereareiam.anvil.environment.execution.managed.ManagedProcessService;
import me.whereareiam.anvil.environment.execution.managed.process.PortSelection;
import me.whereareiam.anvil.launcher.adapter.execution.ExecutionPlanMapper;
import me.whereareiam.anvil.launcher.adapter.provisioning.ArtifactPlatformSource;
import me.whereareiam.anvil.launcher.adapter.provisioning.ProvisionedPlatformJavaSource;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.planning.DefaultPlatformPlanner;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class ProcessLauncherIntegrationTest {
	@TempDir Path directory;

	@Test
	void retainsWorkspaceAndBorrowedAgentWhileEachGenerationGetsFreshCredentials() throws Exception {
		Path executable = FixtureArtifacts.process();
		Path asset = directory.resolve("source.txt");
		Files.writeString(asset, "first");
		var declaration = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.local(executable))
				.minecraftVersion("1.21.11")
				.workspace(WorkspacePlan.builder().asset(WorkspaceAsset.builder()
						.source(AssetSource.path(asset)).target(Path.of("installed.txt")).build()).build())
				.build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(declaration)
				.processTimeouts(ProcessTimeouts.builder().startup(Duration.ofSeconds(5)).build()).build();
		var options = EngineDefaults.resolve(EngineOptions.builder().workDirectory(directory.resolve("work"))
				.cacheDirectory(directory.resolve("cache"))
				.eulaAccepted(true)
				.processTimeouts(ProcessTimeouts.builder().shutdown(Duration.ofSeconds(2)).build())
				.build());
		List<String> calls = new ArrayList<>();
		List<String> tokens = new ArrayList<>();
		List<Integer> ports = new ArrayList<>();
		List<String> preparation = new ArrayList<>();
		AtomicReference<AgentClient> borrowed = new AtomicReference<>();
		AtomicInteger resolutions = new AtomicInteger();
		PlatformProvider provider = new PlatformProvider() {
			@Override
			public @NotNull String id() { return "test"; }
			@Override
			public @NotNull Class<? extends MinecraftProcess> configurationType() { return MinecraftServer.class; }
			@Override
			public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
				throw new AssertionError("The fixture of '" + process.name() + "' is a local JAR");
			}
			@Override
			public @NotNull Path executable(
					@NotNull MinecraftProcess process,
					@NotNull Path jar,
					@NotNull PlatformContext context
			) throws IOException {
				assertEquals("first", Files.readString(context.workDirectory().resolve("installed.txt")));
				preparation.add("executable");
				resolutions.incrementAndGet();
				return jar;
			}
			@Override
			public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
				preparation.add("configure");
				if (borrowed.get() != null) assertThrows(AgentException.class, () -> borrowed.get().request(operation("during"), null));
			}
			@Override
			public @NotNull Pattern readinessPattern() { return Pattern.compile("READY"); }
			@Override
			public @NotNull URL versionData() {
				return ProcessLauncherIntegrationTest.class.getResource("/me/whereareiam/anvil/launcher/assembly/fixture-versions.toml");
			}
			@Override
			public PlatformAgentDescriptor platformAgent() {
				return PlatformAgentDescriptor.builder().entrypointClassName("fixture").build();
			}
		};
		try (var workbench = new LocalWorkbench(options, Map.of("local", new LocalExecutionProvider()))) {
			var platforms = new DefaultPlatformPlanner(options, Map.of(provider.id(), provider),
					new ArtifactPlatformSource(workbench), descriptor -> executable,
					new ProvisionedPlatformJavaSource(workbench.java()));
			var launcher = new ProcessLauncher(
					options,
					workbench,
					new ManagedProcessService(workbench.executions()),
					workbench.workspaces(),
					platforms,
					(port, token, timeout) -> {
						ports.add(port);
						tokens.add(token);

						return agent(tokens.size(), calls);
					},
					new ExecutionPlanMapper(options, workbench)
			);
			var agents = new ScenarioAgentDirectory();
			try (var group = launcher.prepare(platforms.plan(scenario), agents, null, null, Map.of())) {
				assertEquals(List.of("executable"), preparation);
				assertTrue(tokens.isEmpty());
				assertTrue(group.all().isEmpty());
				group.startAll();
				var original = group.server("server");
				borrowed.set(agents.require("server"));
				borrowed.get().request(operation("before"), null);
				Files.writeString(asset, "second");
				var replacement = group.restart("server");
				assertSame(borrowed.get(), agents.require("server"));
				borrowed.get().request(operation("after"), null);
				assertEquals(ProcessState.STOPPED, original.state());
				assertEquals(ProcessState.READY, replacement.state());
				assertEquals(original.address(), replacement.address());
				assertEquals(1, resolutions.get());
				assertNotEquals(tokens.get(0), tokens.get(1));
				assertEquals(ports.get(0), ports.get(1));
				assertNotEquals(original.address().getPort(), ports.getFirst());
				assertEquals("second", replacement.files().read("installed.txt"), "A restart installs ALWAYS assets again");
			}
		}
		assertEquals(List.of("1:before", "1:close", "2:after", "2:close"), calls);
		assertEquals(List.of("executable", "configure", "configure"), preparation);
	}

	@Test
	void fillsTheAddressOfAProcessListenerIntoTextAssets() throws Exception {
		Path executable = FixtureArtifacts.process();
		var declaration = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.local(executable))
				.minecraftVersion("1.21.11")
				.listener("link")
				.workspace(WorkspacePlan.builder().asset(WorkspaceAsset.builder()
						.source(AssetSource.text("${anvil.process.server.host}:${anvil.process.server.listener.link}"))
						.target(Path.of("link.txt")).build()).build())
				.build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(declaration).build();
		var options = EngineDefaults.resolve(EngineOptions.builder().workDirectory(directory.resolve("work"))
				.cacheDirectory(directory.resolve("cache")).eulaAccepted(true).build());
		try (var workbench = new LocalWorkbench(options, Map.of("local", new LocalExecutionProvider()))) {
			var platforms = new DefaultPlatformPlanner(options, Map.of("test", fixtureProvider()),
					new ArtifactPlatformSource(workbench), descriptor -> executable,
					new ProvisionedPlatformJavaSource(workbench.java()));
			var launcher = new ProcessLauncher(
					options,
					workbench,
					new ManagedProcessService(workbench.executions()),
					workbench.workspaces(),
					platforms,
					(port, token, timeout) -> agent(1, new ArrayList<>()),
					new ExecutionPlanMapper(options, workbench)
			);
			try (var group = launcher.prepare(platforms.plan(scenario), new ScenarioAgentDirectory(), null, null, Map.of())) {
				group.startAll();
				var server = group.server("server");
				assertEquals("127.0.0.1:" + server.listener("link").getPort(),
						server.files().read("link.txt"));
			}
		}
	}

	@Test
	void acceptsADebuggerOnTheDebugListenerOfADebuggedProcess() throws Exception {
		Path executable = FixtureArtifacts.process();
		var declaration = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.local(executable)).minecraftVersion("1.21.11").build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(declaration).build();
		var options = EngineDefaults.resolve(EngineOptions.builder().workDirectory(directory.resolve("work"))
				.cacheDirectory(directory.resolve("cache")).eulaAccepted(true).debugProcess("server").build());
		try (var workbench = new LocalWorkbench(options, Map.of("local", new LocalExecutionProvider()))) {
			var platforms = new DefaultPlatformPlanner(options, Map.of("test", fixtureProvider()),
					new ArtifactPlatformSource(workbench), descriptor -> executable,
					new ProvisionedPlatformJavaSource(workbench.java()));
			var launcher = new ProcessLauncher(
					options,
					workbench,
					new ManagedProcessService(workbench.executions()),
					workbench.workspaces(),
					platforms,
					(port, token, timeout) -> agent(1, new ArrayList<>()),
					new ExecutionPlanMapper(options, workbench)
			);
			try (var group = launcher.prepare(platforms.plan(scenario), new ScenarioAgentDirectory(), null, null, Map.of())) {
				group.startAll();
				var debugger = group.server("server").listener("debug");
				try (var socket = new Socket(debugger.getAddress(), debugger.getPort())) {
					socket.getOutputStream().write("JDWP-Handshake".getBytes(StandardCharsets.US_ASCII));
					assertEquals("JDWP-Handshake", new String(socket.getInputStream().readNBytes(14), StandardCharsets.US_ASCII));
				}
			}
		}
	}

	@Test
	void runsAContainerWithItsProviderBeforeTheServerAndNamesEachToTheOther() throws Exception {
		Path executable = FixtureArtifacts.process();
		var declaration = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.local(executable))
				.minecraftVersion("1.21.11")
				.workspace(WorkspacePlan.builder().asset(WorkspaceAsset.builder()
						.source(AssetSource.text("${anvil.process.redis.host}:${anvil.process.redis.port}"))
						.target(Path.of("redis.txt")).build()).build())
				.build();
		var container = ContainerProcess.builder().name("redis").image("redis:7.2-alpine").port(6379)
				.environment("SERVER", "${anvil.process.server.host}:${anvil.process.server.port}")
				.readyLog("READY")
				.executionProviderId("images")
				.build();
		var scenario = AnvilScenario.builder().name("test").entrypoint("server").server(declaration).container(container).build();
		var options = EngineDefaults.resolve(EngineOptions.builder().workDirectory(directory.resolve("work"))
				.cacheDirectory(directory.resolve("cache")).eulaAccepted(true).build());
		var images = new ShellImages();
		try (var workbench = new LocalWorkbench(options, Map.of("local", new LocalExecutionProvider(), "images", images))) {
			var platforms = new DefaultPlatformPlanner(options, Map.of("test", fixtureProvider()),
					new ArtifactPlatformSource(workbench), descriptor -> executable,
					new ProvisionedPlatformJavaSource(workbench.java()));
			var launcher = new ProcessLauncher(
					options,
					workbench,
					new ManagedProcessService(workbench.executions()),
					workbench.workspaces(),
					platforms,
					(port, token, timeout) -> agent(1, new ArrayList<>()),
					new ExecutionPlanMapper(options, workbench)
			);
			try (var group = launcher.prepare(platforms.plan(scenario), new ScenarioAgentDirectory(), null, null, Map.of())) {
				group.startAll();
				var redis = group.container("redis");
				var server = group.server("server");

				assertEquals("127.0.0.1:" + redis.port(6379).getPort(), server.files().read("redis.txt"));
				assertEquals(server.address().getHostString() + ":" + server.address().getPort(), images.environment.get("SERVER"));
				assertEquals(1, images.started.get());
			}
		}
	}

	/**
	 * Runs a container's image as a shell that prints its readiness line, as an execution provider for images would.
	 */
	private static final class ShellImages implements ExecutionProvider {
		private final PortSelection ports = new PortSelection();
		private final AtomicInteger started = new AtomicInteger();
		private volatile Map<String, String> environment = Map.of();

		@Override
		public @NotNull String id() { return "images"; }
		@Override
		public boolean preservesClientAddress() { return true; }
		@Override
		public boolean connectsEnvironments() { return true; }
		@Override
		public @NotNull ExecutionSession open(@NotNull ExecutionContext context, @NotNull ExecutionServices services) {
			return new ExecutionSession() {
				@Override
				public @NotNull Process launch(@NotNull JavaMainLaunch launch) {
					throw new AssertionError("Only containers run here");
				}

				@Override
				public @NotNull ProcessTarget prepare(@NotNull ProcessRequest request) {
					assertNotNull(request.image());
					var address = new InetSocketAddress("127.0.0.1", ports.reserve("127.0.0.1"));
					return new ProcessTarget() {
						@Override
						public @NotNull InetSocketAddress address() { return address; }
						@Override
						public @NotNull InetSocketAddress peerAddress() { return InetSocketAddress.createUnresolved("redis-alias", 6379); }
						@Override
						public @NotNull String bindAddress() { return "0.0.0.0"; }
						@Override
						public @NotNull InetSocketAddress agentAddress() { throw new UnsupportedOperationException(); }
						@Override
						public int agentPort() { throw new UnsupportedOperationException(); }
						@Override
						public @NotNull String agentBindAddress() { throw new UnsupportedOperationException(); }
						@Override
						public @NotNull Map<String, InetSocketAddress> listeners() { return Map.of("6379", address); }
						@Override
						public @NotNull Map<String, InetSocketAddress> peerListeners() { return Map.of("6379", peerAddress()); }
						@Override
						public @NotNull ProcessExecution start(@NotNull ProcessLaunch launch) {
							environment = ((ImageLaunch) launch).environment();
							started.incrementAndGet();
							try {
								return new LocalProcess(new ProcessBuilder("sh", "-c", "echo READY; exec sleep 60")
										.redirectErrorStream(true)
										.start());
							} catch (IOException failure) {
								throw new UncheckedIOException(failure);
							}
						}
						@Override
						public void close() {
							ports.release(address.getPort());
						}
					};
				}

				@Override
				public void close() {
				}
			};
		}
	}

	private static PlatformProvider fixtureProvider() {
		return new PlatformProvider() {
			@Override
			public @NotNull String id() { return "test"; }
			@Override
			public @NotNull Class<? extends MinecraftProcess> configurationType() { return MinecraftServer.class; }
			@Override
			public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
				throw new AssertionError("The fixture of '" + process.name() + "' is a local JAR");
			}
			@Override
			public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
			}
			@Override
			public @NotNull Pattern readinessPattern() { return Pattern.compile("READY"); }
			@Override
			public @NotNull URL versionData() {
				return ProcessLauncherIntegrationTest.class.getResource("/me/whereareiam/anvil/launcher/assembly/fixture-versions.toml");
			}
		};
	}

	private AgentClient agent(int generation, List<String> calls) {
		return new AgentClient() {
			@Override
			public boolean available() {
				return true;
			}

			@Override
			public <Q, R> R request(@NotNull AgentOperation<Q, R> operation, Q request) {
				calls.add(generation + ":" + operation.name());
				return operation.responseType().cast(true);
			}
			@Override
			public void close() { calls.add(generation + ":close"); }
		};
	}

	private static AgentOperation<Void, Boolean> operation(String name) {
		return AgentOperation.<Void, Boolean>builder().name(name).requestType(Void.class).responseType(Boolean.class).build();
	}
}
