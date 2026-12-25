package me.whereareiam.anvil.buildlogic.fixture

import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.testing.Test

/** Declares fixture artifacts consumed as tracked files, outside the parent test classpath. */
open class FixtureInputs(private val project: Project) {
	private val registered = mutableSetOf<String>()
	private val artifactFiles = linkedMapOf<String, FileCollection>()

	fun toolingExtension() = fixture("tooling-extension", "test-tooling-extension")
	fun process() = fixture("process", "test-process")
	fun installer() = fixture("installer", "test-installer")
	fun serverPlugin() = fixture("server-plugin", "test-server-plugin")
	fun extension() = fixture("extension-normal", "test-extension", "normal")
	fun brokenExtension() = fixture("extension-broken", "test-extension", "broken")
	fun observationExtension() = fixture("extension-observation", "test-extension", "observation")
	fun javaLibrary() = fixture("java-library", "test-java-library")

	/** The mod that lets the live NeoForge servers take players' identities from a proxy, as its authors publish it. */
	fun forwardingMod(mod: Provider<MinimalExternalModuleDependency>) = register("forwarding-mod", mod)

	/**
	 * Returns declared fixture files for another task or tooling launch without resolving their artifacts.
	 * Keys match the suffixes of the standard anvil.testkit.fixture JVM properties.
	 */
	fun artifacts(): Map<String, FileCollection> = artifactFiles.toMap()

	private fun fixture(key: String, artifact: String, variant: String? = null) =
		register(key, "me.whereareiam.anvil.testkit:$artifact:${project.version}", variant)

	private fun register(key: String, dependency: Any, variant: String? = null) {
		if (!registered.add(key)) return

		val configurationName = "fixture" + key.split('-').joinToString("") { part -> part.replaceFirstChar(Char::uppercase) }
		val configuration = project.configurations.create(configurationName) {
			isCanBeConsumed = false
			isCanBeResolved = true
			isTransitive = false
			attributes {
				attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
				attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category::class.java, Category.LIBRARY))
				attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, project.objects.named(LibraryElements::class.java, LibraryElements.JAR))
				if (variant != null) attribute(Attribute.of("me.whereareiam.anvil.testkit.variant", String::class.java), variant)
			}
		}
		project.dependencies.add(configuration.name, dependency)
		artifactFiles[key] = configuration
		val arguments = project.objects.newInstance(FixtureJvmArguments::class.java).apply {
			propertyName.set("anvil.testkit.fixture.$key")
			artifactFiles.from(configuration)
		}
		project.tasks.withType(Test::class.java).configureEach {
			jvmArgumentProviders.add(arguments)
		}
	}
}
