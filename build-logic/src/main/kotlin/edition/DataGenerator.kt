package me.whereareiam.anvil.buildlogic.edition

import me.whereareiam.anvil.buildlogic.module.catalog
import me.whereareiam.anvil.buildlogic.module.library
import org.gradle.api.Project
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.kotlin.dsl.getByType

/**
 * The `generator` source set of an edition data module, such as `data-block` or `data-registry`: Java beside the
 * data's own model, so the shipped data and the codec that writes and reads it exist once. It compiles against the
 * main classes with Jackson and the module's own dependencies, and the module's tests compile against it too.
 *
 * @return the source set, created on the first call
 */
fun Project.dataGeneratorSourceSet(): SourceSet {
	val sourceSets = extensions.getByType<SourceSetContainer>()
	sourceSets.findByName(NAME)?.let { return it }

	val main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME)
	val generator = sourceSets.create(NAME) {
		compileClasspath += files(main.java.classesDirectory)
		runtimeClasspath += files(main.java.classesDirectory)
	}
	configurations.getByName("generatorImplementation")
		.extendsFrom(configurations.getByName("api"), configurations.getByName("implementation"))
	configurations.getByName("generatorCompileOnly").extendsFrom(configurations.getByName("compileOnly"))
	dependencies.add("generatorImplementation", catalog.library("jackson-databind"))
	dependencies.add("generatorImplementation", catalog.library("jackson-toml"))

	val test = sourceSets.getByName(SourceSet.TEST_SOURCE_SET_NAME)
	test.compileClasspath += generator.output
	test.runtimeClasspath += generator.output
	configurations.getByName("testImplementation").extendsFrom(configurations.getByName("generatorImplementation"))

	return generator
}

private const val NAME = "generator"
