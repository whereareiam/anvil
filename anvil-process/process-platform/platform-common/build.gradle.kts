plugins {
	id("module-api")
	id("module-test-fixtures")
}

description = "What Anvil's platform providers share: the files every Minecraft server reads and the builds PaperMC publishes"

// The platform group only organizes: this API stays in the process family, as the providers that use it do.
architecture {
	family = ":anvil-process"
}

dependencies {
	api(projects.anvilProcess.processApi)

	implementation(libs.jackson.databind)

	testImplementation(projects.anvilEnvironment.provisioning.provisioningWorkspace)
	testImplementation(testFixtures(projects.anvilProcess.processApi))
}
