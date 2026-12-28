plugins {
	id("packaging-publication")
	id("module-platform-provider")
}

description = "Spigot platform provider for Anvil"

toolkitPublish {
	artifactId.set("platform-spigot-provider")
}

dependencies {
	api(projects.anvilProcess.processApi)

	implementation(projects.anvilProcess.processPlatform.platformCommon)
	implementation(libs.jackson.yaml)

	platformAgent(projects.anvilProcess.processPlatform.platformBukkit.bukkitAgent)
	platformAgent(projects.anvilProcess.processPlatform.platformBukkit.bukkitStartup)

	testImplementation(projects.anvilEnvironment.provisioning.provisioningWorkspace)
	testImplementation(testFixtures(projects.anvilProcess.processApi))
}
