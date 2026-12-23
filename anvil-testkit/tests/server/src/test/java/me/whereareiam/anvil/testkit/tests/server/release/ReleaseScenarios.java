package me.whereareiam.anvil.testkit.tests.server.release;

import me.whereareiam.anvil.api.process.type.ProcessLifetime;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.integration.junit.AnvilScenarioFactory;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import org.jetbrains.annotations.NotNull;

/**
 * Builds the scenario of the release under test, whose server outlives each test so the release suite starts it
 * once.
 *
 * <p>The server's overworld is flat ground in a biome without mobs, structures or water, so a chunk far from the
 * players takes no time to generate, and the ground is at one height everywhere: a player moved along it stands, where
 * one left in the air is kicked for flying. The server keeps few chunks around a player, since every join and every move
 * to another world has it generate them, which the older releases do one after another while the player waits.</p>
 */
public final class ReleaseScenarios implements AnvilScenarioFactory<Release> {
	private static final String FLAT_GROUND = """
			{"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:stone","height":3}],\
			"biome":"minecraft:the_void","structures":{"structures":{}}}""";

	private static final String CHUNKS_AROUND_A_PLAYER = "4";

	@Override
	public @NotNull AnvilScenario create(@NotNull Release declaration) {
		AnvilScenario release = CompatibilityScenarioFactory.releaseScenario(TestedRelease.version());

		return release.toBuilder()
				.clearServers()
				.servers(release.servers().stream()
						.map(server -> server.toBuilder()
								.lifetime(ProcessLifetime.ENGINE)
								.setting("level-type", "flat")
								.setting("generator-settings", FLAT_GROUND)
								.setting("view-distance", CHUNKS_AROUND_A_PLAYER)
								.setting("simulation-distance", CHUNKS_AROUND_A_PLAYER)
								.build())
						.toList())
				.build();
	}
}
