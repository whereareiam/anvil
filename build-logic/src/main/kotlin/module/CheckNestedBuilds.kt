package me.whereareiam.anvil.buildlogic.module

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.io.File

/**
 * Verifies that every build a module's tests run with Gradle's TestKit runs in the TestKit directory that Toolkit's
 * testkit plugin makes, whose Gradle properties turn file watching off. With file watching, a test that edits a build
 * file and builds again at once can get the old file's result.
 *
 * The check reads the calls in the compiled test classes: a module whose tests create a `GradleRunner` must apply the
 * plugin, and no test names a TestKit directory of its own.
 */
@CacheableTask
abstract class CheckNestedBuilds : DefaultTask() {
	/**
	 * The compiled classes of the module's test suites.
	 */
	@get:Classpath
	abstract val classes: ConfigurableFileCollection

	/**
	 * Whether the module applies the testkit plugin.
	 */
	@get:Input
	abstract val pluginApplied: Property<Boolean>

	/**
	 * Summary of the checked classes.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val files = classes.files.filter(File::isDirectory)
			.flatMap { root -> root.walkTopDown().filter { it.isFile && it.name.endsWith(".class") }.toList() }
		val breaches = files.flatMap { breaches(it.readBytes(), pluginApplied.get()) }.sorted()

		report.get().asFile.writeText("${files.size} test classes checked for nested builds\n" + breaches.joinToString("") { "$it\n" })
		if (breaches.isNotEmpty())
			throw GradleException("Builds that tests run must not watch files:\n" + breaches.joinToString("\n") { "  $it" })
	}

	companion object {
		/**
		 * The Toolkit plugin that turns file watching off for the builds a project's tests run.
		 */
		const val PLUGIN = "me.whereareiam.toolkit.testkit"

		private const val RUNNER = "org/gradle/testkit/runner/GradleRunner"

		/**
		 * Returns what a test class does that lets a nested build watch files.
		 *
		 * @param bytes the class file
		 * @param pluginApplied whether the class's module applies the testkit plugin
		 * @return one sentence per breach, naming the class
		 */
		fun breaches(bytes: ByteArray, pluginApplied: Boolean): List<String> {
			val reader = ClassReader(bytes)
			val calls = runnerCalls(reader)
			val name = reader.className.replace('/', '.')

			return buildList {
				if ("create" in calls && !pluginApplied) add("$name creates a GradleRunner; its module must apply id(\"$PLUGIN\")")
				if ("withTestKitDir" in calls) add("$name names a TestKit directory of its own; use the one the testkit plugin makes")
			}
		}

		private fun runnerCalls(reader: ClassReader): Set<String> {
			val calls = mutableSetOf<String>()
			val methods = object : MethodVisitor(Opcodes.ASM9) {
				override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
					if (owner == RUNNER) calls += name
				}
			}
			reader.accept(object : ClassVisitor(Opcodes.ASM9) {
				override fun visitMethod(
					access: Int,
					name: String,
					descriptor: String,
					signature: String?,
					exceptions: Array<out String>?,
				): MethodVisitor = methods
			}, ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES)

			return calls
		}
	}
}
