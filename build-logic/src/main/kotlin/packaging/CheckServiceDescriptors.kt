package me.whereareiam.anvil.buildlogic.packaging

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.util.jar.JarFile

/**
 * Verifies that a module's own JAR ships no service descriptor (`META-INF/services/<service>`) of a service whose
 * providers another project owns. `ServiceLoader` installs every provider a class path offers, so a descriptor in the
 * wrong JAR installs that provider wherever the JAR goes: an agent client that shipped the agent server's provider
 * would open an embedded endpoint in the host.
 *
 * The check reads the JAR the module builds itself, before any shading, so an assembly that embeds the owner's JAR
 * still ships the owner's descriptor.
 */
@CacheableTask
abstract class CheckServiceDescriptors : DefaultTask() {
	/**
	 * The module's own JAR.
	 */
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val jar: RegularFileProperty

	/**
	 * Each service the module must not provide, by binary name, with the project that owns its providers.
	 */
	@get:Input
	abstract val ownedServices: MapProperty<String, String>

	/**
	 * Summary of the service descriptors the JAR ships.
	 */
	@get:OutputFile
	abstract val report: RegularFileProperty

	@TaskAction
	fun check() {
		val owned = ownedServices.get()
		val shipped = JarFile(jar.get().asFile).use { archive ->
			archive.entries().toList().map { it.name }
				.filter { it.startsWith(descriptorDirectory) && it.length > descriptorDirectory.length && !it.endsWith("/") }
				.map { it.removePrefix(descriptorDirectory) }
				.sorted()
		}
		val offending = shipped.filter(owned::containsKey).map { "$descriptorDirectory$it, which only ${owned.getValue(it)} ships" }

		report.get().asFile.writeText("${shipped.size} service descriptors checked\n" + shipped.joinToString("") { "$it\n" })
		if (offending.isNotEmpty())
			throw GradleException("${jar.get().asFile.name} must not ship providers of services another project owns:\n"
				+ offending.joinToString("\n") { "  $it" })
	}

	private companion object {
		const val descriptorDirectory = "META-INF/services/"
	}
}
