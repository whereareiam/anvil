package me.whereareiam.anvil.integration.gradle.artifact.type;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.file.FileCollection;
import org.jetbrains.annotations.NotNull;

/**
 * What a named Anvil artifact is built from: a project of the build, a dependency, a module coordinate, or files.
 * A project, a dependency and a coordinate resolve to their own runtime JAR alone; files are taken as they are.
 *
 * <pre>{@code
 * ArtifactNotation.project(project(":plugin"));
 * ArtifactNotation.coordinate("com.example:support-plugin:1.2.3");
 * ArtifactNotation.files(files("fixtures/server.jar"));
 * }</pre>
 */
public sealed interface ArtifactNotation
		permits ArtifactNotation.ProjectArtifact, ArtifactNotation.DependencyArtifact, ArtifactNotation.Coordinate,
		ArtifactNotation.Files {
	/**
	 * Names the runtime JAR a project of the build produces.
	 *
	 * @param project the producing project
	 * @return the notation
	 */
	static @NotNull ArtifactNotation project(@NotNull Project project) {
		return new ProjectArtifact(project);
	}

	/**
	 * Names the runtime JAR of a dependency.
	 *
	 * @param dependency the dependency
	 * @return the notation
	 */
	static @NotNull ArtifactNotation dependency(@NotNull Dependency dependency) {
		return new DependencyArtifact(dependency);
	}

	/**
	 * Names the runtime JAR of a module by its coordinate.
	 *
	 * @param coordinate {@code group:name:version}, optionally followed by a classifier
	 * @return the notation
	 * @throws IllegalArgumentException when the text is no such coordinate
	 */
	static @NotNull ArtifactNotation coordinate(@NotNull String coordinate) {
		if (coordinate.chars().filter(character -> character == ':').count() < 2)
			throw new IllegalArgumentException("An artifact coordinate is group:name:version, not '" + coordinate
					+ "'; register files through files(...) or the project layout");

		return new Coordinate(coordinate);
	}

	/**
	 * Names files as they are, such as a task's output or a JAR in the project.
	 *
	 * @param files the files
	 * @return the notation
	 */
	static @NotNull ArtifactNotation files(@NotNull FileCollection files) {
		return new Files(files);
	}

	/**
	 * The runtime JAR a project of the build produces.
	 */
	@Getter
	@EqualsAndHashCode
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	final class ProjectArtifact implements ArtifactNotation {
		/**
		 * The producing project.
		 */
		private final @NotNull Project project;
	}

	/**
	 * The runtime JAR of a dependency.
	 */
	@Getter
	@EqualsAndHashCode
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	final class DependencyArtifact implements ArtifactNotation {
		/**
		 * The dependency.
		 */
		private final @NotNull Dependency dependency;
	}

	/**
	 * The runtime JAR of a module, named by its {@code group:name:version} coordinate.
	 */
	@Getter
	@EqualsAndHashCode
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	final class Coordinate implements ArtifactNotation {
		/**
		 * The coordinate.
		 */
		private final @NotNull String coordinate;
	}

	/**
	 * Files taken as they are.
	 */
	@Getter
	@EqualsAndHashCode
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	final class Files implements ArtifactNotation {
		/**
		 * The files.
		 */
		private final @NotNull FileCollection files;
	}
}
