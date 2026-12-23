plugins {
	id("packaging-publication")
	id("module-platform-provider")
}

description = "Velocity platform provider for Anvil"

toolkitPublish {
	artifactId.set("platform-velocity-provider")
}

dependencies {
	api(projects.anvilProcess.processApi)

	implementation(projects.anvilProcess.processPlatform.platformCommon)
	implementation(libs.jackson.databind)
	implementation(libs.jackson.toml)

	platformAgent(projects.anvilProcess.processPlatform.platformVelocity.velocityAgent)

	testImplementation(projects.anvilEnvironment.provisioning.provisioningWorkspace)
	testImplementation(testFixtures(projects.anvilProcess.processApi))
	testImplementation(testFixtures(projects.anvilProcess.processPlatform.platformCommon))
}
