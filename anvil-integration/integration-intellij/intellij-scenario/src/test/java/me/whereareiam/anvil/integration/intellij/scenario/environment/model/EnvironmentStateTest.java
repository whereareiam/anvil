package me.whereareiam.anvil.integration.intellij.scenario.environment.model;

import me.whereareiam.anvil.integration.intellij.ScenarioFixtures;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSessionFixture;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.process.type.ProcessState;
import me.whereareiam.anvil.tooling.api.type.SessionState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentStateTest {
	private static final String NAME = "“Player registration”";

	@Test
	void saysWhyAnEnvironmentThatIsNotRunningCannotStartAnything() {
		assertEquals(NAME + " is starting", state(SessionState.STARTING, true).availability(null).getReason());
		assertEquals(NAME + " is stopping", state(SessionState.STOPPING, true).availability("paper").getReason());
		assertEquals(NAME + " has ended", state(SessionState.STOPPED, false).availability(null).getReason());
	}

	@Test
	void startsTheScenarioWhileAProcessOrTheSetupIsLeft() {
		assertTrue(running(true, ready("paper")).availability(null).isAvailable());
		assertTrue(running(false, ready("paper"), ready("proxy")).availability(null).isAvailable());
		assertEquals(NAME + " is already running",
				running(true, ready("paper"), ready("proxy")).availability(null).getReason());
	}

	@Test
	void startsOnlyAProcessThatDoesNotRun() {
		EnvironmentState state = running(true, ready("paper"), process("proxy", ProcessState.FAILED));

		assertEquals("This process is already running", state.availability("paper").getReason());
		assertTrue(state.availability("proxy").isAvailable());
	}

	@Test
	void takesCommandsOnlyForAReadyProcessOfARunningEnvironment() {
		EnvironmentState state = running(true, ready("paper"), process("proxy", ProcessState.STARTING));

		assertTrue(state.isReady("paper"));
		assertFalse(state.isReady("proxy"));
		assertFalse(state.isReady("unknown"));
		assertFalse(state(SessionState.STOPPING, true, ready("paper")).isReady("paper"));
		assertFalse(state(SessionState.RUNNING, false, ready("paper")).isReady("paper"));
	}

	@Test
	void stopsWhileStartingOrRunning() {
		assertTrue(state(SessionState.STARTING, true).canStop());
		assertTrue(state(SessionState.RUNNING, true).canStop());
		assertFalse(state(SessionState.STOPPING, true).canStop());
		assertFalse(state(SessionState.STARTING, false).canStop());
	}

	private static EnvironmentState running(boolean setupComplete, ProcessSnapshot... processes) {
		return state(SessionSnapshot.builder().state(SessionState.RUNNING).setupComplete(setupComplete), true, processes);
	}

	private static EnvironmentState state(SessionState state, boolean active, ProcessSnapshot... processes) {
		return state(SessionSnapshot.builder().state(state), active, processes);
	}

	private static EnvironmentState state(
			SessionSnapshot.SessionSnapshotBuilder snapshot,
			boolean active,
			ProcessSnapshot... processes
	) {
		return EnvironmentState.builder()
				.scenario(ScenarioFixtures.scenario())
				.snapshot(snapshot.processes(List.of(processes)).build())
				.active(active)
				.build();
	}

	private static ProcessSnapshot ready(String name) {
		return process(name, ProcessState.READY);
	}

	private static ProcessSnapshot process(String name, ProcessState state) {
		return ProcessSnapshot.builder()
				.name(name)
				.executionId(EnvironmentSessionFixture.executionId(name))
				.displayName(name)
				.state(state)
				.host("127.0.0.1")
				.port(25565)
				.workDirectory("/workspace/" + name)
				.build();
	}
}
