plugins {
	id("module-edition")
	id("module-registry-data")
}

architecture {
	dependsOnApis = setOf(projects.anvilPlayer.playerApi.path)
}

description = "Registry keys of every Minecraft: Java Edition release Anvil supports, looked up by registry and numeric ID"

dependencies {
	api(projects.anvilPlayer.playerApi)
}

// registry-data.toml pins the vanilla server of each protocol, whose data reports (reports/registries.json) number
// every entry of the registries this module carries. pinRegistryData runs them and commits the data below
// src/main/resources; the ordinary build only reads it.
registryData.generate(
	generator = "me.whereareiam.anvil.edition.java.data.registry.RegistryDataGenerator",
	packagePath = "me/whereareiam/anvil/edition/java/data/registry",
	dataFile = "registries-{protocol}.dat",
)
