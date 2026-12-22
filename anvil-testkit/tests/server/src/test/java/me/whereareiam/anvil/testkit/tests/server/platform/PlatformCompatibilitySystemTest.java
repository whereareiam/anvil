package me.whereareiam.anvil.testkit.tests.server.platform;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.capability.dispatch.Dispatch;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.players.PlayerWatch;
import me.whereareiam.anvil.capability.players.Players;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.capability.world.DimensionWatch;
import me.whereareiam.anvil.capability.world.World;
import me.whereareiam.anvil.capability.worlds.Worlds;
import me.whereareiam.anvil.capability.worlds.model.WorldCreation;
import me.whereareiam.anvil.capability.worlds.model.WorldLocation;
import me.whereareiam.anvil.capability.worlds.type.WorldGenerator;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.testkit.tests.server.fixture.FixtureAgentProbeProvider;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.time.Duration;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Logs a player in on Spigot and behind each proxy, runs console commands and an agent extension on every process,
 * creates a world and moves the player into it, and moves the player between the backends of a proxy.
 */
class PlatformCompatibilitySystemTest {
	@TestFactory
	Stream<DynamicTest> runsEveryPlatformScenario() {
		return PlatformSelection.select(CompatibilityScenarioFactory.platformScenarios()).stream()
				.map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> verify(scenario)));
	}

	private void verify(AnvilScenario scenario) {
		EngineOptions options = EngineOptions.builder().eulaAccepted(true).build();
		try (ScenarioEngine engine = AnvilLauncher.create(options); var context = engine.start(scenario)) {
			SimulatedPlayer alice = context.players().create("Alice");
			for (var process : context.processes().servers()) {
				assertEquals("external:matrix", process.capability(FixtureAgentProbeProvider.Probe.class).echo("matrix"));
				assertTrue(process.capability(Dispatch.class).execute("list"), process.name() + " must accept a console command");
			}
			for (var proxy : scenario.proxies()) {
				String command = proxy.platform().equals(Platforms.VELOCITY) ? "velocity version" : "glist";
				assertTrue(context.processes().get(proxy.name()).capability(Dispatch.class).execute(command),
						proxy.name() + " must accept a console command");
			}
			Session session = alice.capability(Session.class);
			Messages messages = alice.capability(Messages.class);
			Players first = context.processes().server(scenario.proxies().isEmpty() ? "server" : "lobby").capability(Players.class);
			PlayerWatch arrivals = first.watch();
			Players proxy = scenario.proxies().isEmpty() ? null
					: context.processes().proxy(scenario.proxies().getFirst().name()).capability(Players.class);
			PlayerWatch moves = proxy == null ? null : proxy.watch();
			session.connect();
			session.connected(Duration.ofSeconds(30));
			messages.received("anvil:welcome", Duration.ofSeconds(20));
			messages.command("anvil-fixture ping");
			messages.received("anvil:pong", Duration.ofSeconds(10));
			arrivals.joined(alice, Duration.ofSeconds(10));
			assertEquals("Alice", first.profile(alice).orElseThrow().username());
			Worlds worlds = context.processes().server(scenario.proxies().isEmpty() ? "server" : "lobby").capability(Worlds.class);
			World world = alice.capability(World.class);
			DimensionWatch dimensions = world.dimensions();
			worlds.send(alice, WorldLocation.builder().world("minecraft:the_nether").x(0.5).y(140).z(0.5).build());
			dimensions.entered(Key.minecraft("the_nether"), Duration.ofSeconds(10));
			assertEquals("minecraft:the_nether", worlds.location(alice).orElseThrow().world());
			worlds.create(WorldCreation.builder().key("anvil_platform").generator(WorldGenerator.FLAT).build());
			worlds.send(alice, "anvil_platform");
			dimensions.entered(Key.minecraft("anvil_platform"), Duration.ofSeconds(10));
			worlds.send(alice, "overworld");
			dimensions.entered(Key.minecraft("overworld"), Duration.ofSeconds(10));
			worlds.delete("anvil_platform");
			assertEquals(Optional.empty(), worlds.world("anvil_platform"));
			if (scenario.proxies().isEmpty()) return;

			moves.joined(alice, Duration.ofSeconds(10));
			moves.joined(alice, "lobby", Duration.ofSeconds(10));
			assertEquals(Optional.of("lobby"), proxy.backend(alice));
			PlayerWatch transfers = context.processes().server("game").capability(Players.class).watch();
			DimensionWatch switches = world.dimensions();
			messages.command("anvil-fixture transfer game");
			transfers.joined(alice, Duration.ofSeconds(15));
			switches.changed(change -> change.to().equals(Key.minecraft("overworld")), Duration.ofSeconds(15));
			assertEquals(Optional.of(Key.minecraft("overworld")), world.dimension());
			arrivals.left(alice, Duration.ofSeconds(10));
			moves.left(alice, "lobby", Duration.ofSeconds(10));
			moves.joined(alice, "game", Duration.ofSeconds(10));
			moves.neverJoined(alice, "lobby", Duration.ofSeconds(1));
			assertEquals(Optional.of("game"), proxy.backend(alice));
			assertEquals("Alice", proxy.profile(alice).orElseThrow().username());
			messages.command("anvil-fixture ping");
			messages.received("anvil:pong", Duration.ofSeconds(10));
		}
	}
}
