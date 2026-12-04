package me.whereareiam.anvil.buildlogic.library

import me.whereareiam.toolkit.linkage.Linkage
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Verifies that a library's common project, its worker shell, provider and worker host, links against nothing its
 * releases bring: no main class references a class of the [packages] that each release carries in its own locked
 * closure, such as the protocol library itself and the libraries whose versions a release pins. The worker loads
 * those from the closure of the release it runs, so only the client segments, which the worker selects per release,
 * may use them.
 *
 * The check reads every class, field and method a class file links against, including the types of its signatures,
 * and ignores text that is only a string constant.
 */
@CacheableTask
abstract class CheckReleaseIsolation : DefaultTask() {
	/**
	 * The common project's compiled main classes.
	 */
	@get:Classpath
	abstract val classes: ConfigurableFileCollection

	/**
	 * The packages the releases bring, such as `io.netty`; a package covers its subpackages.
	 */
	@get:Input
	abstract val packages: SetProperty<String>

	/**
	 * Summary of the checked classes and each reference into a release package.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val released = packages.get()
		if (released.isEmpty())
			throw GradleException("$path names no packages; list the packages the library's releases bring in releaseIsolation { }")
		released.firstOrNull { !packageName.matches(it) }?.let { throw GradleException("$path: '$it' is not a package name") }

		val roots = classes.files.filter(File::isDirectory)
		val checked = roots.sumOf { root -> root.walkTopDown().count { it.isFile && it.name.endsWith(".class") } }
		if (checked == 0) throw GradleException("$path found no main classes to check in ${classes.files}")

		val prefixes = released.map { it.replace('.', '/') + "/" }
		val offending = Linkage.of(roots.map(File::toPath)).references()
			.filter { reference -> prefixes.any(reference.owner()::startsWith) }
			.map { "${it.from().replace('/', '.')} -> ${it.owner().replace('/', '.')}" }
			.toSortedSet()

		report.get().asFile.writeText("$checked classes checked for release packages\n" + offending.joinToString("") { "$it\n" })
		if (offending.isNotEmpty())
			throw GradleException("The library's common classes must not reference what its releases bring "
				+ "(${released.sorted().joinToString()}); only client segments may:\n" + offending.joinToString("\n") { "  $it" })
	}

	private companion object {
		val packageName = Regex("""\p{javaJavaIdentifierStart}\p{javaJavaIdentifierPart}*(\.\p{javaJavaIdentifierStart}\p{javaJavaIdentifierPart}*)*""")
	}
}
