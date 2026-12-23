package me.whereareiam.anvil.workbench.protocol;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.java.model.JavaArchive;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.network.model.NetworkPolicy;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.api.process.model.ContainerProcess;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.ScenarioRequirements;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.model.ProcessLaunch;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionHeader;
import me.whereareiam.anvil.workbench.protocol.connection.model.Upload;
import me.whereareiam.anvil.workbench.protocol.execution.model.OpenSession;
import me.whereareiam.anvil.workbench.protocol.execution.model.PreparedTarget;
import me.whereareiam.anvil.workbench.protocol.execution.model.StartProcess;
import me.whereareiam.anvil.workbench.protocol.file.model.FileBytes;
import me.whereareiam.anvil.workbench.protocol.file.model.ReadFile;
import me.whereareiam.anvil.workbench.protocol.file.model.ReadFileBytes;
import me.whereareiam.anvil.workbench.protocol.message.model.EngineMessage;
import me.whereareiam.anvil.workbench.protocol.message.model.Heartbeat;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.message.model.Response;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.WireLine;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReadFacts;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReportedFacts;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class WireMapperTest {
	private final ObjectMapper mapper = WireMapper.create();

	@Test
	void carriesAScenarioWithItsProcessesAndWorkspacesButNotItsHook() throws Exception {
		AnvilScenario scenario = AnvilScenario.builder()
				.name("network")
				.entrypoint("proxy")
				.server(MinecraftServer.builder()
						.name("lobby")
						.platform("paper")
						.distribution(Distribution.remote("1.21.11", "132"))
						.javaSelection(JavaSelection.builder()
								.requirement(JavaRequirement.builder().featureVersion(21).build())
								.source(JavaArchive.builder()
										.uri(URI.create("https://example.com/jdk.tar.gz"))
										.sha256("a".repeat(64))
										.build())
								.build())
						.workspace(WorkspacePlan.builder()
								.asset(WorkspaceAsset.builder()
										.source(AssetSource.path(Path.of("/build/libs/plugin.jar")))
										.target(Path.of("plugins", "plugin.jar"))
										.build())
								.build())
						.setting("difficulty", "peaceful")
						.build())
				.proxy(MinecraftProxy.builder()
						.name("proxy")
						.platform("velocity")
						.distribution(Distribution.remote("3.5.1", "615"))
						.server("lobby")
						.defaultServer("lobby")
						.build())
				.container(ContainerProcess.builder().name("redis").image("redis:7").port(6379).build())
				.processTimeouts(ProcessTimeouts.builder().startup(Duration.ofSeconds(90)).build())
				.requirements(ScenarioRequirements.builder().reach("sessionserver.mojang.com").memoryMegabytes(4096).build())
				.setupHook(context -> { })
				.build();

		AnvilScenario carried = mapper.readValue(mapper.writeValueAsString(scenario), AnvilScenario.class);

		assertEquals(scenario.toBuilder().setupHook(null).build(), carried);
		assertEquals("plugins/plugin.jar", mapper.readTree(mapper.writeValueAsString(scenario))
				.at("/servers/0/workspace/assets/0/target").asText(), "Relative paths mean the same on either side");
	}

	@Test
	void keepsTheTypeOfAnInterfaceAModelHolds() throws Exception {
		MinecraftProcess process = MinecraftProxy.builder().name("proxy").platform("velocity")
				.distribution(Distribution.local(Path.of("/opt/velocity.jar"))).server("lobby").defaultServer("lobby").build();
		ProcessLaunch launch = JavaCommand.builder().jar(Path.of("/srv/anvil/cache/paper.jar")).memoryMegabytes(1024)
				.jvmArgument("-Dexample=true").environmentVariable("ANVIL_AGENT_PORT", "25566").build();

		assertEquals(process, mapper.readValue(mapper.writeValueAsString(process), MinecraftProcess.class));
		assertEquals(launch, mapper.readValue(mapper.writeValueAsString(launch), ProcessLaunch.class));
	}

	@Test
	void carriesExecutionRequestsAddressesAndFacts() throws Exception {
		ProcessRequest request = ProcessRequest.builder().name("lobby").workspace(Path.of("/srv/anvil/work/run/lobby"))
				.agent(true).listener("metrics").build();
		WorkbenchFacts facts = WorkbenchFacts.builder().workbenchName("workstation").processors(16).memoryMegabytes(65536)
				.execution("docker").loopbackExecution("local")
				.unavailableExecution("local", "the operator allows only docker").reachableHost("*").build();
		InetSocketAddress address = new InetSocketAddress("127.0.0.1", 25565);
		InetSocketAddress alias = InetSocketAddress.createUnresolved("lobby", 25565);

		assertEquals(request, mapper.readValue(mapper.writeValueAsString(request), ProcessRequest.class));
		assertEquals(facts, mapper.readValue(mapper.writeValueAsString(facts), WorkbenchFacts.class));
		assertEquals(mapper.writeValueAsString(facts), mapper.writeValueAsString(new ReportedFacts(facts)));
		assertEquals(new ReportedFacts(facts), mapper.treeToValue(mapper.valueToTree(facts), ReportedFacts.class));

		PreparedTarget target = PreparedTarget.builder().handle("target").address(address).peerAddress(address)
				.bindAddress("0.0.0.0").agentPort(0).noAgent("a container runs no agent")
				.listeners(Map.of("metrics", address)).peerListeners(Map.of()).build();

		assertEquals(target, mapper.readValue(mapper.writeValueAsString(target), PreparedTarget.class));
		assertEquals(address, mapper.readValue(mapper.writeValueAsString(address), InetSocketAddress.class));
		assertEquals(alias.toString(), mapper.readValue(mapper.writeValueAsString(alias), InetSocketAddress.class).toString());
	}

	@Nested
	class Messages {
		@Test
		void carriesRequestsAsTheirOwnTypes() throws Exception {
			WorkbenchRequest<?> read = new ReadFile(Path.of("/srv/anvil/work/run/lobby"), "server.properties");
			WorkbenchRequest<?> open = new OpenSession("docker", ExecutionContext.builder().processPriority(ProcessPriority.LOW)
					.networkPolicy(NetworkPolicy.builder().bindAddress("127.0.0.1").build()).build());
			WorkbenchRequest<?> start = new StartProcess("target", JavaCommand.builder().jar(Path.of("/srv/anvil/cache/paper.jar"))
					.memoryMegabytes(1024).build());

			for (WorkbenchRequest<?> request : new WorkbenchRequest<?>[]{read, open, start, new ReadFacts()})
				assertEquals(new Request(7, request), roundTrip(new Request(7, request), Request.class));
			assertEquals("ReadFile", mapper.readTree(mapper.writeValueAsString(read)).path("request").asText());
		}

		@Test
		void greetsWithWhatTheWorkbenchMayDownload() throws Exception {
			WorkbenchRequest<?> hello = new Hello(2, DownloadPolicy.builder().refresh(true).build());

			assertEquals(new Request(1, hello), roundTrip(new Request(1, hello), Request.class));
			assertEquals("{\"request\":\"Hello\",\"version\":2,\"downloads\":{\"offline\":false,\"refresh\":true,\"java\":true}}",
					mapper.writeValueAsString(hello));
		}

		/**
		 * The workbench can tell an engine to use the same Anvil version only when it can read the engine's greeting.
		 */
		@Test
		void readsTheVersionOfAnEngineThatNamesNoDownloads() throws Exception {
			var line = mapper.readValue("{\"id\":1,\"request\":{\"request\":\"Hello\",\"version\":1}}", EngineMessage.class);

			assertEquals(1, assertInstanceOf(Hello.class, assertInstanceOf(Request.class, line).request()).version());
		}

		@Test
		void carriesFileBytesUnchanged() throws Exception {
			byte[] database = {'S', 'Q', 'L', 0, (byte) 0xFF, (byte) 0xC3, 0x28};
			WorkbenchRequest<?> read = new ReadFileBytes(Path.of("/srv/anvil/work/run/lobby"), "plugins/Example/example.db");

			assertEquals(new Request(7, read), roundTrip(new Request(7, read), Request.class));
			assertEquals("ReadFileBytes", mapper.readTree(mapper.writeValueAsString(read)).path("request").asText());
			assertEquals(new FileBytes(database), mapper.treeToValue(mapper.valueToTree(new FileBytes(database)), FileBytes.class));
		}

		@Test
		void carriesAnswersEventsAndHeaders() throws Exception {
			ServerMessage done = new Response(7, mapper.valueToTree(new Done()), null);
			ServerMessage failed = new Response(8, null, WireErrors.describe(new IllegalStateException("closed")));
			ServerMessage reverse = new ReverseConnection("waiting", 25600);
			ConnectionHeader upload = new Upload("token", "session", "a".repeat(64), "plugin.jar", false, 1024);

			assertEquals(done, roundTrip(done, ServerMessage.class));
			Response carried = (Response) roundTrip(failed, ServerMessage.class);
			assertEquals(8, carried.id());
			assertEquals(((Response) failed).failure(), carried.failure());
			assertEquals(reverse, roundTrip(reverse, ServerMessage.class));
			assertEquals(upload, roundTrip(upload, ConnectionHeader.class));
			assertEquals(new Heartbeat(), roundTrip(new Heartbeat(), ServerMessage.class));
			assertEquals(new Heartbeat(), roundTrip(new Heartbeat(), EngineMessage.class));
		}

		private <T extends WireLine> T roundTrip(T message, Class<T> type) throws Exception {
			ByteArrayOutputStream line = new ByteArrayOutputStream();
			WireLines.write(mapper, line, message);
			return WireLines.read(mapper, new ByteArrayInputStream(line.toByteArray()), type);
		}
	}
}
