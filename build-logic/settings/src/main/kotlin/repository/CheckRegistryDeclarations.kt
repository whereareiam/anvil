package me.whereareiam.anvil.buildlogic.repository

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileTree
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Verifies that every build script and documentation page declares the registry exclusively for Anvil's and the
 * toolkit's modules, as [RegistryDeclarations] describes.
 */
@CacheableTask
abstract class CheckRegistryDeclarations : DefaultTask() {
	/**
	 * The scripts and pages to read.
	 */
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val files: ConfigurableFileTree

	/**
	 * Summary of the checked files.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val root = files.dir
		val checked = files.files.sorted()
		val breaches = checked.flatMap { file ->
			RegistryDeclarations.breaches(file.readText()).map { "${file.relativeTo(root).invariantSeparatorsPath}:$it" }
		}

		report.get().asFile.writeText("${checked.size} files checked for the registry\n" + breaches.joinToString("") { "$it\n" })
		if (breaches.isNotEmpty())
			throw GradleException("The registry must be declared in exclusiveContent { } with " +
				"includeGroupAndSubgroups(\"${RegistryDeclarations.GROUP}\"), or a failing repository before it hides its plugins:\n" +
				breaches.joinToString("\n") { "  $it" })
	}
}
