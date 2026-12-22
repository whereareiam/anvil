plugins {
	id("module-api")
}

description = "The files every Minecraft server platform writes, for Anvil's platform providers"

// The platform group only organizes: this API stays in the process family, as the providers that use it do.
architecture {
	family = ":anvil-process"
}

dependencies {
	api(projects.anvilProcess.processApi)

	testImplementation(projects.anvilEnvironment.provisioning.provisioningWorkspace)
	testImplementation(testFixtures(projects.anvilProcess.processApi))
}
