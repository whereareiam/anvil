package me.whereareiam.anvil.integration.gradle.artifact;

import me.whereareiam.anvil.integration.gradle.artifact.type.ArtifactNotation;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.file.FileCollection;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArtifactRegistryTest {
	@TempDir
	private Path directory;

	@Test
	void tellsEachListenerOfEveryArtifactRegisteredBeforeAndAfterIt() {
		Project project = project();
		ArtifactRegistry registry = new ArtifactRegistry(project);
		List<String> heard = new ArrayList<>();
		registry.register("plugin", files(project, "plugin.jar"));

		registry.onRegistered((name, files) -> heard.add(name));
		registry.register("extension", files(project, "extension.jar"));

		assertEquals(List.of("plugin", "extension"), heard);
	}

	@Test
	void takesFilesAsTheyAre() {
		Project project = project();
		ArtifactRegistry registry = new ArtifactRegistry(project);
		List<FileCollection> registered = new ArrayList<>();
		registry.onRegistered((name, files) -> registered.add(files));

		registry.register("plugin", files(project, "libs/plugin.jar"));

		assertEquals(Set.of(new File(project.getProjectDir(), "libs/plugin.jar")), registered.getFirst().getFiles());
	}

	@Test
	void resolvesAProjectOrCoordinatesToTheirOwnJarAlone() {
		Project project = project();
		Project producer = ProjectBuilder.builder().withName("producer").withParent(project).build();
		ArtifactRegistry registry = new ArtifactRegistry(project);
		List<FileCollection> registered = new ArrayList<>();
		registry.onRegistered((name, files) -> registered.add(files));

		registry.register("producer", ArtifactNotation.project(producer));
		registry.register("library", ArtifactNotation.coordinate("com.example:library:1.0"));

		for (FileCollection files : registered)
			assertFalse(assertInstanceOf(Configuration.class, files).isTransitive());
	}

	@Test
	void refusesNamesOutsideItsAlphabetAndDuplicates() {
		Project project = project();
		ArtifactRegistry registry = new ArtifactRegistry(project);
		ArtifactNotation plugin = files(project, "plugin.jar");
		registry.register("my-plugin_1.0", plugin);

		assertThrows(IllegalArgumentException.class, () -> registry.register("my plugin", plugin));
		assertThrows(IllegalArgumentException.class, () -> registry.register("plugin/jar", plugin));
		assertThrows(IllegalArgumentException.class, () -> registry.register("my-plugin_1.0", files(project, "other.jar")));
	}

	@Test
	void refusesACoordinateWithoutGroupNameAndVersion() {
		assertThrows(IllegalArgumentException.class, () -> ArtifactNotation.coordinate("plugin.jar"));
		assertThrows(IllegalArgumentException.class, () -> ArtifactNotation.coordinate("com.example:library"));
	}

	private static ArtifactNotation files(Project project, String path) {
		return ArtifactNotation.files(project.files(path));
	}

	private Project project() {
		return ProjectBuilder.builder().withProjectDir(directory.toFile()).build();
	}
}
