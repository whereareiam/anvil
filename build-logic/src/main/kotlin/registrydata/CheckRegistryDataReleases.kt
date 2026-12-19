package me.whereareiam.anvil.buildlogic.registrydata

import me.whereareiam.anvil.buildlogic.library.LibraryProtocols
import me.whereareiam.anvil.buildlogic.registrydata.pin.RegistryDataPinsFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Checks that `registry-data.toml` lists exactly the protocols the protocol libraries speak, that every row pins its
 * server, and that the module commits the data of every row and of no other protocol. A protocol a library adds
 * without a pinned and generated row fails the check, so a supported release can never lack registry data.
 */
abstract class CheckRegistryDataReleases : DefaultTask() {
	/**
	 * The pins file.
	 */
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val pins: RegularFileProperty

	/**
	 * The protocol libraries' release files, such as `mcprotocol-releases.toml`.
	 */
	@get:InputFiles
	@get:PathSensitive(PathSensitivity.NAME_ONLY)
	abstract val libraryReleases: ConfigurableFileCollection

	/**
	 * The committed resource directory of the data's package.
	 */
	@get:InputDirectory
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val data: DirectoryProperty

	/**
	 * The name of a protocol's data file, with `{protocol}` standing for its number, such as `registries-{protocol}.dat`.
	 */
	@get:Input
	abstract val dataFile: Property<String>

	/**
	 * A marker the task writes once the check passed, so it runs again only when an input changed.
	 */
	@get:OutputFile
	abstract val marker: RegularFileProperty

	@TaskAction
	fun check() {
		val name = RegistryDataPinsFile.NAME
		val releases = RegistryDataPinsFile.read(pins.get().asFile).releases
		val rows = releases.map { it.protocol }.toSet()
		val unpinned = releases.filterNot { it.pinned }.map { "$name does not pin the server of protocol ${it.protocol} yet" }
		val files = data.get().asFile.listFiles().orEmpty().map { it.name }.toSet()
		val expected = rows.associateBy { dataFile.get().replace(PROTOCOL, it.toString()) }
		val ungenerated = expected.filterKeys { it !in files }.values.map { "protocol $it has no generated $name data" }
		val (prefix, suffix) = dataFile.get().split(PROTOCOL, limit = 2)
		val stale = files.filter { it.startsWith(prefix) && it.endsWith(suffix) && it !in expected }
			.map { "$it belongs to no row of $name" }
		val problems = LibraryProtocols.problems(name, rows, libraryReleases.files) + unpinned + ungenerated + stale
		if (problems.isNotEmpty())
			throw GradleException("$name must pin and generate the protocol of each protocol library release; run "
				+ "pinRegistryData after changing it:\n" + problems.joinToString("\n") { "  $it" })

		marker.get().asFile.writeText("$name pins and generates every protocol library release's protocol\n")
	}

	private companion object {
		const val PROTOCOL = "{protocol}"
	}
}
