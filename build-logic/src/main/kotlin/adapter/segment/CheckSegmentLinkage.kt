package me.whereareiam.anvil.buildlogic.adapter.segment

import me.whereareiam.anvil.buildlogic.library.ReleaseClasspath
import me.whereareiam.toolkit.linkage.ClassPath
import me.whereareiam.toolkit.linkage.JdkClasses
import me.whereareiam.toolkit.linkage.Linkage
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.jvm.toolchain.JavaLauncher
import java.io.File

/**
 * Verifies that a segment's classes link against every library release it serves, as workers load them.
 *
 * Workers run a segment on the locked closure of a release and the host's class path, which the segment's own class
 * paths without the library stand for, so every reference of the segment's classes must link there for the compiled release and
 * for each later release the segment serves: the class or member exists, inherited members resolve through
 * superclasses and interfaces, classes stay classes or interfaces, members stay static or instance, and the class
 * that references a class or member may still access it. The worker checks a segment it loads with the same Toolkit
 * linkage library, so the build and the worker apply one rule.
 */
@CacheableTask
abstract class CheckSegmentLinkage : DefaultTask() {
	/**
	 * The segment's classes, its own and those it takes from its base chain.
	 */
	@get:Classpath
	abstract val classes: ConfigurableFileCollection

	/**
	 * The segment's compile and runtime class paths, which stand for the worker's host entries once the library is
	 * taken out of them.
	 */
	@get:Classpath
	abstract val host: ConfigurableFileCollection

	/**
	 * The compiled release's module with its runtime dependencies, which the worker takes from a release's closure
	 * instead of the host.
	 */
	@get:Classpath
	abstract val library: ConfigurableFileCollection

	/**
	 * The locked closure of the release the segment compiles against.
	 */
	@get:Nested
	abstract val release: Property<ReleaseClasspath>

	/**
	 * The locked closures of the later releases the segment serves until the next segment starts.
	 */
	@get:Nested
	abstract val laterReleases: ListProperty<ReleaseClasspath>

	/**
	 * The JDK of the project's toolchain, which the classes run on.
	 */
	@get:Nested
	abstract val jdk: Property<JavaLauncher>

	/**
	 * Summary of the checked releases and problems.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val classes = classes.files.filter(File::exists)
		val linkage = Linkage.of(classes.map(File::toPath))
		val host = host.files - library.files
		val compiled = release.get()
		val (ownProblems, laterProblems) = JdkClasses.open(jdk.get().metadata.installationPath.asFile.toPath()).use { jdk ->
			fun problems(release: ReleaseClasspath): List<String> {
				val roots = (classes + release.files.files + host).map(File::toPath)
				return ClassPath.open(roots, jdk).use { classpath -> linkage.problems(classpath) }
					.map { "${release.version.get()} (Minecraft ${release.minecraft.get()}): $it" }
			}

			problems(compiled) to laterReleases.get().flatMap(::problems)
		}
		writeReport(linkage.references().size, ownProblems + laterProblems)

		if (ownProblems.isNotEmpty())
			throw GradleException("Segment does not link against the closure that release data locks for its own release "
				+ "${compiled.version.get()}; pin the release again or fix its [[release.artifact]] tables:\n"
				+ (ownProblems + laterProblems).joinToString("\n") { "  $it" })
		if (laterProblems.isNotEmpty())
			throw GradleException("Segment does not link against every release it serves; add a segment for the first failing release:\n"
				+ laterProblems.joinToString("\n") { "  $it" })
	}

	private fun writeReport(references: Int, problems: List<String>) {
		val checked = laterReleases.get().joinToString { it.version.get() }.ifEmpty { "none" }
		report.get().asFile.writeText(buildString {
			appendLine("compiled against ${release.get().version.get()}; $references references")
			appendLine("later releases: $checked")
			problems.forEach(::appendLine)
		})
	}
}
