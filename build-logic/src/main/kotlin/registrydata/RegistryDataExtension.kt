package me.whereareiam.anvil.buildlogic.registrydata

import me.whereareiam.anvil.buildlogic.edition.dataGeneratorSourceSet
import me.whereareiam.anvil.buildlogic.library.LibraryProtocols
import me.whereareiam.anvil.buildlogic.registrydata.pin.PinRegistryData
import me.whereareiam.anvil.buildlogic.registrydata.pin.RegistryDataPinsFile
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register
import org.gradle.language.base.plugins.LifecycleBasePlugin
import javax.inject.Inject

/**
 * The `registryData` extension of the `module-registry-data` convention: it makes a module carry registry data
 * generated from the vanilla server's data reports, which `registry-data.toml` pins per protocol.
 *
 * <pre>
 * registryData.generate(
 *     generator = "me.whereareiam.anvil.edition.java.data.registry.RegistryDataGenerator",
 *     packagePath = "me/whereareiam/anvil/edition/java/data/registry",
 *     dataFile = "registries-{protocol}.dat",
 * )
 * </pre>
 */
abstract class RegistryDataExtension @Inject constructor(private val project: Project) {
	/**
	 * Wires the data: the `generator` source set ([dataGeneratorSourceSet]), whose [generator] class writes the
	 * committed resources below [packagePath] from the servers' reports, `pinRegistryData`, which downloads and runs
	 * the servers, and `checkRegistryDataReleases`, which `check` runs. The ordinary build only reads the committed
	 * data; it never downloads or runs a server.
	 *
	 * @param dataFile the name of a protocol's data file, with `{protocol}` standing for its number
	 */
	fun generate(generator: String, packagePath: String, dataFile: String) = with(project) {
		require("{protocol}" in dataFile) { "The data file '$dataFile' must name its protocol as {protocol}" }
		val pinsFile = layout.projectDirectory.file(RegistryDataPinsFile.NAME)
		val data = layout.projectDirectory.dir("src/main/resources/$packagePath")

		val check = tasks.register<CheckRegistryDataReleases>("checkRegistryDataReleases") {
			description = "Checks that ${RegistryDataPinsFile.NAME} pins and generates the protocol of every protocol library release."
			group = LifecycleBasePlugin.VERIFICATION_GROUP
			pins.set(pinsFile)
			libraryReleases.from(LibraryProtocols.releaseFiles(this@with))
			this.data.set(data)
			this.dataFile.set(dataFile)
			marker.set(layout.buildDirectory.file("checks/registry-data-releases"))
		}
		tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) { dependsOn(check) }

		val generatorSet = dataGeneratorSourceSet()
		tasks.register<PinRegistryData>("pinRegistryData") {
			group = GROUP
			description = "Pins the vanilla server of every protocol in ${RegistryDataPinsFile.NAME}, runs its data reports and generates the registry data."
			pins.set(pinsFile)
			generatorClasspath.from(generatorSet.runtimeClasspath)
			this.generator.set(generator)
			destination.set(data)
			workDirectory.set(layout.buildDirectory.dir("tmp/pinRegistryData"))
		}
	}

	private companion object {
		const val GROUP = "minecraft data"
	}
}
