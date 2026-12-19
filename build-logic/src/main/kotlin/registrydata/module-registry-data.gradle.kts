import me.whereareiam.anvil.buildlogic.registrydata.RegistryDataExtension

plugins {
	id("module-api")
}

// A module carrying registry data generated from the vanilla server's data reports, such as data-registry. Its build
// file wires the data through registryData.generate(...); only pinRegistryData downloads and runs servers, and the
// ordinary build reads the data the module commits.
extensions.create<RegistryDataExtension>("registryData", project)
