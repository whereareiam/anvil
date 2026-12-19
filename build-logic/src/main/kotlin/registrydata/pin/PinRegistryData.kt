package me.whereareiam.anvil.buildlogic.registrydata.pin

import com.fasterxml.jackson.databind.ObjectMapper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.process.ExecOperations
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject

/**
 * Pins the server of every row of `registry-data.toml` and generates the module's committed registry data from the
 * servers' data reports.
 *
 * For each row the task reads the server JAR's SHA-1 from Mojang's version manifest, pins it when the row has none and
 * fails when it differs from the pin, downloads only that server JAR and checks it, and runs the server's data
 * generator with `--reports` on a Gradle toolchain of the row's Java: a bundler JAR, as every server from 1.18 on is,
 * through `-DbundlerMainClass=net.minecraft.data.Main -jar`, an older one with `net.minecraft.data.Main` on its class
 * path. The module's [generator] then reads each `reports/registries.json` and rewrites the data in [destination].
 * The downloaded servers and their reports stay in [workDirectory] only while the task runs.
 */
@UntrackedTask(because = "It rewrites the pins file and the committed data in place, and downloads and runs servers")
abstract class PinRegistryData : DefaultTask() {
	/**
	 * The pins file, read and rewritten in place.
	 */
	@get:Internal
	abstract val pins: RegularFileProperty

	/**
	 * The class path of the module's generator.
	 */
	@get:Classpath
	abstract val generatorClasspath: ConfigurableFileCollection

	/**
	 * The generator's main class, which takes its request as one JSON argument.
	 */
	@get:Internal
	abstract val generator: Property<String>

	/**
	 * The committed resource directory of the data's package, which the generator replaces.
	 */
	@get:Internal
	abstract val destination: DirectoryProperty

	/**
	 * Where the servers are downloaded to and run, emptied when the task ends.
	 */
	@get:Internal
	abstract val workDirectory: DirectoryProperty

	@get:Inject
	protected abstract val toolchains: JavaToolchainService

	@get:Inject
	protected abstract val exec: ExecOperations

	@TaskAction
	fun pin() {
		val file = pins.get().asFile
		val current = RegistryDataPinsFile.read(file)
		val work = workDirectory.get().asFile
		try {
			val reports = mutableListOf<Map<String, Any>>()
			val pinned = MojangVersions().use { versions ->
				RegistryDataPins(current.releases.map { release ->
					val jar = versions.server(release.minecraft)
					if (release.pinned && release.server != jar.sha1)
						throw GradleException("Mojang's server of Minecraft ${release.minecraft} has the SHA-1 ${jar.sha1}, "
							+ "but ${file.name} pins ${release.server} for protocol ${release.protocol}; pins never change "
							+ "silently, so check the server and clear the pin only on purpose")

					val directory = File(work, release.minecraft)
					val server = File(directory, "server.jar")
					versions.download(jar, server)
					reports += mapOf(
						"protocol" to release.protocol,
						"minecraft" to release.minecraft,
						"server" to jar.sha1,
						"registries" to report(release, server, directory).absolutePath,
					)
					release.copy(server = jar.sha1)
				})
			}

			val request = mapOf("output" to destination.get().asFile.absolutePath, "protocols" to reports)
			exec.javaexec {
				classpath = generatorClasspath
				mainClass.set(generator)
				args(ObjectMapper().writeValueAsString(request))
			}
			file.writeText(RegistryDataPinsFile.format(pinned, path))
			logger.lifecycle("Pinned the servers of ${pinned.releases.size} protocols and generated their registry data")
		} finally {
			work.deleteRecursively()
		}
	}

	/**
	 * Runs the server's data reports in [directory] and returns its `registries.json`.
	 */
	private fun report(release: RegistryDataPins.Release, server: File, directory: File): File {
		val launcher = toolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(release.java)) }.get()
		val output = File(directory, "generated")
		val main = "net.minecraft.data.Main"
		val launch = if (bundles(server)) listOf("-DbundlerMainClass=$main", "-jar", server.absolutePath)
		else listOf("-cp", server.absolutePath, main)
		logger.lifecycle("Reporting the registries of Minecraft ${release.minecraft} on Java ${release.java}")
		exec.exec {
			executable = launcher.executablePath.asFile.absolutePath
			workingDir = directory
			args(launch + listOf("--reports", "--output", output.absolutePath))
		}

		val registries = File(output, "reports/registries.json")
		if (!registries.isFile) throw GradleException("The server of Minecraft ${release.minecraft} reported no $registries")
		return registries
	}

	/**
	 * Whether [server] is a bundler JAR, which carries the server and its libraries inside and names them in
	 * `META-INF/versions.list`.
	 */
	private fun bundles(server: File): Boolean = ZipFile(server).use { it.getEntry("META-INF/versions.list") != null }
}
