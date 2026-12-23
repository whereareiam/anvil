package me.whereareiam.anvil.testkit.tests.server.behavior.extension;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.exception.CapabilityUnavailableException;
import me.whereareiam.anvil.api.player.PlayerCapability;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.capability.dispatch.Dispatch;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.movement.Movement;
import me.whereareiam.anvil.capability.movement.model.Position;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import me.whereareiam.anvil.testkit.support.TestExtensionLoader;
import me.whereareiam.anvil.testkit.tests.server.scenario.Paper12111SystemScenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests an external protocol library and capabilities calling extensions installed in a real Paper agent.
 */
class ExternalExtensionSystemTest {
	@TempDir
	Path temporary;

	@Test
	void combinesExternalSessionAndMovementCapabilities() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.extension(), true)) {
			SimulatedPlayer player;
			Session session;
			try (ScenarioEngine engine = AnvilLauncher.create(options().toBuilder().protocolLibrary("fixture").build());
				 var context = engine.start(scenario(fixture.artifact()))) {
				player = context.players().create("FixturePlayer");
				assertEquals("FixturePlayer@1.21.11", probe(fixture, player, "label"));
				session = player.capability(Session.class);
				assertFalse(session.state().connected());
				session.connect();
				session.connected();
				player.capability(Movement.class).move(Position.builder().x(1).y(2).z(3).build());
				assertEquals("move:1.0:2.0:3.0", probe(fixture, player, "lastSent"));
				assertThrows(CapabilityUnavailableException.class, () -> player.capability(Messages.class));
				session.disconnect();
				session.disconnected();
				session.rejoin();
				assertTrue(session.state().connected());
			}
			assertTrue(player.state().destroyed());
			assertFalse(session.state().connected());
			assertEquals(List.of("created", "closed"), libraryLifecycle(fixture));
		}
	}

	@Test
	void composesAPlayerWithoutASessionAdapter() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.observationExtension(), false)) {
			try (var engine = AnvilLauncher.create(options()); var context = engine.start(scenario(fixture.artifact()))) {
				var player = context.players().create("Observer");
				assertEquals("Observer@1.21.11", probe(fixture, player, "label"));
				assertFalse(player.hasCapability(Session.class));
				assertEquals("Observer", player.requestedProfile().username());
			}
			assertEquals(List.of("created", "closed"), libraryLifecycle(fixture));
		}
	}

	private EngineOptions options() {
		return EngineOptions.builder().eulaAccepted(true).cacheDirectory(temporary.resolve("cache"))
				.workDirectory(Path.of("build/anvil/external-extension")).build();
	}

	@Test
	void usesProcessCapabilitiesWithoutPlayersAcrossAProcessRestart() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.observationExtension(), false);
			 var engine = AnvilLauncher.create(options())) {
			RunningProcess process;
			Class<? extends ProcessCapability> echoType = fixture.load("external.fixture.capability.echo.ProcessEcho")
					.asSubclass(ProcessCapability.class);
			try (var context = engine.start(scenario(fixture.artifact()))) {
				assertTrue(context.players().all().isEmpty());
				process = context.processes().server("server");
				var echo = process.capability(echoType);
				var dispatch = process.capability(Dispatch.class);
				assertTrue(dispatch.execute("list"));
				assertEquals("fixture:before", echoType.getMethod("echo", String.class).invoke(echo, "before"));
				echoType.getMethod("prefix", String.class).invoke(echo, "first-generation");
				assertEquals("first-generation", echoType.getMethod("prefix").invoke(echo));
				assertEquals("first-generation:changed", echoType.getMethod("echo", String.class).invoke(echo, "changed"));

				var after = context.processes().restart("server");
				assertNotSame(process, after);
				assertEquals(ProcessState.STOPPED, process.state());
				assertEquals(ProcessState.READY, after.state());
				assertSame(echo, after.capability(echoType));
				assertSame(echo, process.capability(echoType));
				assertSame(dispatch, after.capability(Dispatch.class));
				assertTrue(dispatch.execute("list"));
				assertEquals("fixture:after", echoType.getMethod("echo", String.class).invoke(echo, "after"));
				assertEquals("fixture", echoType.getMethod("prefix").invoke(echo));
				echoType.getMethod("prefix", String.class).invoke(echo, "replacement-generation");
				assertEquals("replacement-generation", echoType.getMethod("prefix").invoke(echo));
				assertEquals("replacement-generation:changed", echoType.getMethod("echo", String.class).invoke(echo, "changed"));
				assertTrue(context.players().all().isEmpty());
			}
			assertFalse(process.hasCapability(Dispatch.class));
			assertThrows(CapabilityUnavailableException.class, () -> process.capability(echoType));
		}
	}

	private AnvilScenario scenario(Path extension) {
		AnvilScenario base = new Paper12111SystemScenario().define();
		var server = base.servers().getFirst();
		var workspace = server.workspace().toBuilder().asset(WorkspaceAsset.builder().group("external-agent")
				.source(AssetSource.path(extension))
				.target(Path.of("plugins/anvil-agent-extensions/external.jar")).build()).build();
		return base.toBuilder().name("external-extension").clearServers()
				.server(server.toBuilder().workspace(workspace).build()).build();
	}

	private Object probe(TestExtensionLoader fixture, SimulatedPlayer player, String method) throws Exception {
		Class<? extends PlayerCapability> type = fixture.load("external.fixture.capability.FixtureProbeProvider$Probe")
				.asSubclass(PlayerCapability.class);
		return type.getMethod(method).invoke(player.capability(type));
	}

	/**
	 * What happened to the fixture's protocol libraries, on whichever machine the scenarios ran.
	 */
	private static List<?> libraryLifecycle(TestExtensionLoader fixture) throws ReflectiveOperationException {
		return (List<?>) fixture.load("external.fixture.protocol.FixtureLibraryProvider").getMethod("lifecycle").invoke(null);
	}
}
