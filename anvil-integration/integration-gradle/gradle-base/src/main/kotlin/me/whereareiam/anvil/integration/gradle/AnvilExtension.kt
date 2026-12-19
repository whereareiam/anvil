package me.whereareiam.anvil.integration.gradle

import me.whereareiam.anvil.integration.gradle.artifact.ArtifactRegistry
import me.whereareiam.anvil.integration.gradle.artifact.type.ArtifactNotation
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.artifacts.Dependency
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.TaskProvider
import java.io.File

/**
 * Public Gradle configuration for Anvil engine defaults, artifacts, and execution inputs.
 *
 * Execution adapters read the source set, framework coordinates, EULA acceptance, and artifact
 * registrations from here; consumers configure the engine, the EULA, and named artifacts.
 */
open class AnvilExtension(
    private val objects: ObjectFactory,
    /** Engine defaults shared by foreground execution, JUnit, and editor preparation. */
    val engine: AnvilEngineExtension,
    /** Source set that holds Anvil scenarios, conventionally `src/anvil`. */
    val sourceSet: SourceSet,
    /** Framework version that aligns every Anvil module coordinate. */
    val frameworkVersion: String,
    private val artifacts: ArtifactRegistry,
) {
    private val eula: Property<Boolean> = objects.property(Boolean::class.java).convention(false)

    /** Whether `acceptEula()` was called. */
    val eulaAccepted: Provider<Boolean> = eula

    /** Configures launch defaults shared by foreground execution, JUnit, and editor preparation. */
    fun engine(action: Action<in AnvilEngineExtension>) {
        action.execute(engine)
    }

    /** Records explicit acceptance of Mojang's EULA for generated server runs. */
    fun acceptEula() {
        eula.set(true)
    }

    /**
     * Registers the runtime JAR a project of the build produces as a named artifact for Anvil scenario processes,
     * such as `artifact("plugin-under-test", project(":plugin"))`.
     */
    fun artifact(name: String, project: Project) {
        artifacts.register(name, ArtifactNotation.project(project))
    }

    /** Registers the runtime JAR of a dependency as a named artifact for Anvil scenario processes. */
    fun artifact(name: String, dependency: Dependency) {
        artifacts.register(name, ArtifactNotation.dependency(dependency))
    }

    /**
     * Registers the runtime JAR of a module as a named artifact for Anvil scenario processes, named by its
     * `group:name:version` coordinate, such as `artifact("support-plugin", "com.example:support-plugin:1.2.3")`.
     * A file is registered through one of the file overloads, such as `files("plugin.jar")`.
     */
    fun artifact(name: String, coordinate: String) {
        artifacts.register(name, ArtifactNotation.coordinate(coordinate))
    }

    /** Registers files as a named artifact for Anvil scenario processes. */
    fun artifact(name: String, files: FileCollection) {
        artifacts.register(name, ArtifactNotation.files(files))
    }

    /**
     * Registers the outputs of a task as a named artifact for Anvil scenario processes, such as
     * `artifact("plugin-under-test", tasks.named("jar"))`; the artifact depends on the task.
     */
    fun artifact(name: String, task: TaskProvider<*>) {
        artifacts.register(name, ArtifactNotation.files(objects.fileCollection().from(task)))
    }

    /** Registers a file or directory the build computes, such as a task's archive file, as a named artifact. */
    fun artifact(name: String, location: Provider<out FileSystemLocation>) {
        artifacts.register(name, ArtifactNotation.files(objects.fileCollection().from(location)))
    }

    /**
     * Registers a file or directory of the build's layout, such as `layout.projectDirectory.file("server.jar")`, as a
     * named artifact.
     */
    fun artifact(name: String, location: FileSystemLocation) {
        artifacts.register(name, ArtifactNotation.files(objects.fileCollection().from(location)))
    }

    /** Registers a file as a named artifact for Anvil scenario processes. */
    fun artifact(name: String, file: File) {
        artifacts.register(name, ArtifactNotation.files(objects.fileCollection().from(file)))
    }

    /** Connects an execution integration to registered artifact file inputs. */
    fun onArtifact(listener: (String, FileCollection) -> Unit) {
        artifacts.onRegistered { name, files -> listener(name, files) }
    }

    /** Returns the coordinate of one Anvil module at the framework version. */
    fun module(artifact: String): String = "me.whereareiam.anvil:$artifact:$frameworkVersion"
}
