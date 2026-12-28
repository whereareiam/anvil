package me.whereareiam.anvil.platform;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartupRepairTest {
	@ParameterizedTest
	@ValueSource(strings = {"1.16.5", "1.17.1", "1.18.2"})
	void repairsTheVersionsWhoseStartCanHang(String version) {
		assertEquals(List.of(Path.of("anvil-startup-agent.jar")),
				StartupRepair.agents(MinecraftVersion.parse(version)).stream().map(agent -> agent.target()).toList());
	}

	@ParameterizedTest
	@ValueSource(strings = {"1.19.4", "1.21.11", "26.3"})
	void leavesEveryOtherVersionAsItIs(String version) {
		assertEquals(List.of(), StartupRepair.agents(MinecraftVersion.parse(version)));
	}

	@Test
	void leavesAServerOfUnknownVersionAsItIs() {
		assertEquals(List.of(), StartupRepair.agents(null));
	}
}
