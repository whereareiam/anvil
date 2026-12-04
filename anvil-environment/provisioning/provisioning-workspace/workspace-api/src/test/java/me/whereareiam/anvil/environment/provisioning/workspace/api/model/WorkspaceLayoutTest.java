package me.whereareiam.anvil.environment.provisioning.workspace.api.model;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceLayoutTest {
	private static final Path RUN = Path.of("/work/runs/1");
	private static final Path PERSISTENT = Path.of("/work/persistent/survival");
	private static final WorkspaceLayout LAYOUT = WorkspaceLayout.builder()
			.runDirectory(RUN)
			.processDirectory("lobby", RUN.resolve("lobby"))
			.processDirectory("survival", PERSISTENT)
			.build();

	@Test
	void namesTheWorkspaceOfEachDeclaredProcess() {
		assertEquals(RUN.resolve("lobby"), LAYOUT.processDirectory("lobby"));
		assertEquals(PERSISTENT, LAYOUT.processDirectory("survival"));
	}

	@Test
	void refusesAProcessItAssignedNoWorkspace() {
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> LAYOUT.processDirectory("creative"));

		assertTrue(failure.getMessage().contains("creative"));
	}

	@Test
	void refusesChangesToItsAssignments() {
		assertThrows(UnsupportedOperationException.class,
				() -> LAYOUT.processDirectories().put("creative", RUN.resolve("creative")));
	}
}
