package me.whereareiam.anvil.buildlogic.adapter

import me.whereareiam.toolkit.linkage.Linkage
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Verifies that a library side's own classes, its capability wiring, obtain release-specific adapters only through
 * the worker's adapter lookup (`PlayerBindingContext.adapter`): none may reference `java.util.ServiceLoader`. A
 * service lookup of its own would bypass the worker's segment selection and linkage self-check, and its failures
 * would not name the capability they make unavailable.
 */
@CacheableTask
abstract class CheckAdapterLookup : DefaultTask() {
	/**
	 * The side's compiled main classes; a side without sources has none.
	 */
	@get:Classpath
	abstract val classes: ConfigurableFileCollection

	/**
	 * Summary of the checked classes.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val roots = classes.files.filter(File::isDirectory)
		val linkage = Linkage.of(roots.map(File::toPath))
		val checked = roots.sumOf { root -> root.walkTopDown().count { it.isFile && it.name.endsWith(".class") } }
		val offending = linkage.references()
			.filter { it.owner() == serviceLoader }
			.map { it.from().replace('/', '.') }
			.toSortedSet()

		report.get().asFile.writeText("$checked classes checked for service lookups\n" + offending.joinToString("") { "$it\n" })
		if (offending.isNotEmpty())
			throw GradleException("Library side classes must obtain adapters through PlayerBindingContext.adapter(Class), "
				+ "not java.util.ServiceLoader: " + offending.joinToString())
	}

	private companion object {
		const val serviceLoader = "java/util/ServiceLoader"
	}
}
