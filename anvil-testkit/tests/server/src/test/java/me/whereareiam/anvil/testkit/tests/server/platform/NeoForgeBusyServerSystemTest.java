package me.whereareiam.anvil.testkit.tests.server.platform;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.capability.dispatch.Dispatch;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import me.whereareiam.anvil.testkit.support.TestExtensionLoader;
import me.whereareiam.anvil.testkit.tests.server.fixture.LiveScenarios;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dispatches commands to the newest NeoForge release of the live matrix while its server thread is held for longer
 * than a caller of the agent waits, as a mod doing slow work on it holds it. The external fixture extension holds the
 * thread; the server takes the commands at once and runs them in order once the thread is free.
 */
class NeoForgeBusyServerSystemTest {
	@TempDir
	Path temporary;

	@TestFactory
	Stream<DynamicTest> acceptsCommandsWhileItsServerThreadIsBusy() {
		return PlatformSelection.select(List.of(CompatibilityScenarioFactory.neoForgeScenarios().getLast())).stream()
				.map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> verify(scenario)));
	}

	private void verify(AnvilScenario release) throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.observationExtension(), false);
			 ScenarioEngine engine = AnvilLauncher.create(options());
			 var context = LiveScenarios.start(engine, withExtension(release, fixture.artifact()))) {
			RunningProcess server = context.processes().server("server");
			Dispatch dispatch = server.capability(Dispatch.class);
			Class<? extends ProcessCapability> echoType = fixture.load("external.fixture.capability.echo.ProcessEcho")
					.asSubclass(ProcessCapability.class);
			Object echo = server.capability(echoType);
			ConsoleWatch output = server.console().watch();

			echoType.getMethod("hold", Duration.class).invoke(echo, Duration.ofSeconds(8));
			assertTimeout(Duration.ofSeconds(3), () -> assertTrue(dispatch.execute("say anvil:after-hold")));
			output.printed("anvil:held", Duration.ofSeconds(30));
			output.printed("anvil:after-hold", Duration.ofSeconds(10));
		}
	}

	private EngineOptions options() {
		return EngineOptions.builder().eulaAccepted(true).cacheDirectory(temporary.resolve("cache"))
				.workDirectory(Path.of("build/anvil/neoforge-busy-server")).build();
	}

	private static AnvilScenario withExtension(AnvilScenario base, Path extension) {
		var server = base.servers().getFirst();
		var workspace = server.workspace().toBuilder().asset(WorkspaceAsset.builder().group("external-agent")
				.source(AssetSource.path(extension))
				.target(Path.of("plugins/anvil-agent-extensions/external.jar")).build()).build();
		return base.toBuilder().name("neoforge-busy-server").clearServers()
				.server(server.toBuilder().workspace(workspace).build()).build();
	}
}
