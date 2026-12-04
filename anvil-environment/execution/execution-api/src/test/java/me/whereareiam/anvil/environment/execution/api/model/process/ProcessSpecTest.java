package me.whereareiam.anvil.environment.execution.api.model.process;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProcessSpecTest {
	private static final ProcessRequest LOBBY = ProcessRequest.builder()
			.name("lobby")
			.workspace(Path.of("run", "processes", "lobby"))
			.build();

	@Test
	void writesTheConsoleLogToTheWorkspaceWhenNoDirectoryIsNamed() {
		ProcessSpec spec = ProcessSpec.builder().request(LOBBY).build();

		assertEquals(LOBBY.workspace(), spec.consoleDirectory());
	}

	@Test
	void writesTheConsoleLogToTheNamedDirectoryOnTheEnginesMachine() {
		Path engineDirectory = Path.of("build", "anvil", "consoles", "lobby");
		ProcessSpec spec = ProcessSpec.builder().request(LOBBY).consoleDirectory(engineDirectory).build();

		assertEquals(engineDirectory, spec.consoleDirectory());
	}

	@Test
	void collectsItsStartupDependenciesOnce() {
		ProcessSpec spec = ProcessSpec.builder()
				.request(LOBBY)
				.proxy(true)
				.dependency("survival")
				.dependency("creative")
				.dependency("survival")
				.build();

		assertEquals(Set.of("survival", "creative"), spec.dependencies());
	}
}
