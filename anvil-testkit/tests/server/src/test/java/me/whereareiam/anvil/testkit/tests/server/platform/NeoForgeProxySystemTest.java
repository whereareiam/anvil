package me.whereareiam.anvil.testkit.tests.server.platform;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.players.PlayerWatch;
import me.whereareiam.anvil.capability.players.Players;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.testkit.tests.server.fixture.LiveScenarios;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.time.Duration;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Logs a player in through Velocity on every NeoForge release: each server receives the identity the proxy granted,
 * which only the forwarding mod hands over, the player moves between the servers, and joins again after one restarted.
 */
class NeoForgeProxySystemTest {
	@TestFactory
	Stream<DynamicTest> runsEveryNeoForgeReleaseBehindVelocity() {
		return PlatformSelection.select(CompatibilityScenarioFactory.neoForgeProxyScenarios()).stream()
				.map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> verify(scenario)));
	}

	private void verify(AnvilScenario scenario) {
		EngineOptions options = EngineOptions.builder().eulaAccepted(true).build();
		try (ScenarioEngine engine = AnvilLauncher.create(options); var context = LiveScenarios.start(engine, scenario)) {
			SimulatedPlayer alice = context.players().create("Alice");
			Session session = alice.capability(Session.class);
			Players lobby = context.processes().server("lobby").capability(Players.class);
			Players game = context.processes().server("game").capability(Players.class);
			PlayerWatch arrivals = lobby.watch();
			PlayerWatch transfers = game.watch();

			session.connect();
			session.connected(Duration.ofSeconds(30));
			arrivals.joined(alice, Duration.ofSeconds(10));
			assertEquals(alice.grantedProfile(), lobby.profile(alice).orElseThrow());

			alice.capability(Messages.class).command("server game");
			transfers.joined(alice, Duration.ofSeconds(15));
			arrivals.left(alice, Duration.ofSeconds(10));
			assertEquals(alice.grantedProfile(), game.profile(alice).orElseThrow());

			context.processes().restart("lobby");
			PlayerWatch returns = context.processes().server("lobby").capability(Players.class).watch();
			alice.capability(Messages.class).command("server lobby");
			returns.joined(alice, Duration.ofSeconds(15));
		}
	}
}
