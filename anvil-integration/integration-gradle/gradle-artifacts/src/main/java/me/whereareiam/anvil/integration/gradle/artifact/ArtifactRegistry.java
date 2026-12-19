package me.whereareiam.anvil.integration.gradle.artifact;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.gradle.artifact.type.ArtifactNotation;
import org.gradle.api.Named;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.attributes.Category;
import org.gradle.api.attributes.LibraryElements;
import org.gradle.api.attributes.Usage;
import org.gradle.api.file.FileCollection;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Owns named artifact inputs and notifies execution integrations when they are registered.
 */
@RequiredArgsConstructor
public final class ArtifactRegistry {
	private final @NotNull Project project;
	private final @NotNull Map<String, FileCollection> artifacts = new LinkedHashMap<>();
	private final @NotNull List<BiConsumer<String, FileCollection>> listeners = new ArrayList<>();

	/**
	 * Registers one named artifact and tells every listener of it.
	 *
	 * @param name the artifact's name, of letters, digits, {@code .}, {@code _} and {@code -}
	 * @param notation what the artifact is built from
	 * @throws IllegalArgumentException when the name has other characters or is registered already
	 */
	public void register(@NotNull String name, @NotNull ArtifactNotation notation) {
		Objects.requireNonNull(name, "name");
		if (!name.matches("[A-Za-z0-9_.-]+"))
			throw new IllegalArgumentException("Anvil artifact names may contain only letters, digits, '.', '_' and '-'");

		if (artifacts.containsKey(name)) throw new IllegalArgumentException("Duplicate Anvil artifact: " + name);

		FileCollection files = switch (notation) {
			case ArtifactNotation.ProjectArtifact producer ->
					jar(project.getDependencies().project(Map.of("path", producer.getProject().getPath())));
			case ArtifactNotation.DependencyArtifact dependency -> jar(dependency.getDependency());
			case ArtifactNotation.Coordinate coordinate -> jar(project.getDependencies().create(coordinate.getCoordinate()));
			case ArtifactNotation.Files given -> given.getFiles();
		};

		artifacts.put(name, files);
		listeners.forEach(listener -> listener.accept(name, files));
	}

	/**
	 * Resolves only the dependency's own runtime JAR. An artifact is one file, so the producer's runtime
	 * dependencies and non-JAR variants are excluded.
	 */
	private FileCollection jar(Dependency dependency) {
		Configuration configuration = project.getConfigurations().detachedConfiguration(dependency);
		configuration.setTransitive(false);
		configuration.attributes(attributes -> {
			attributes.attribute(Usage.USAGE_ATTRIBUTE, named(Usage.class, Usage.JAVA_RUNTIME));
			attributes.attribute(Category.CATEGORY_ATTRIBUTE, named(Category.class, Category.LIBRARY));
			attributes.attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, named(LibraryElements.class, LibraryElements.JAR));
		});

		return configuration;
	}

	private <T extends Named> T named(Class<T> type, String name) {
		return project.getObjects().named(type, name);
	}

	/**
	 * Tells a listener of every artifact registered so far and of each one registered later.
	 *
	 * @param listener receives each artifact's name and files
	 */
	public void onRegistered(@NotNull BiConsumer<String, FileCollection> listener) {
		listeners.add(listener);
		artifacts.forEach(listener);
	}
}
