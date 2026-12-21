plugins {
	id("module-java")
	id("test-fixtures-consumer")
}

description = "HTTP artifact acquisition and verification for Anvil"

// An installer that fails reports the end of its output through the environment's one OutputTail.
architecture {
	sharedApis = setOf(projects.anvilEnvironment.environmentOutput.path)
}

dependencies {
	implementation(projects.anvilEnvironment.environmentOutput)

	compileOnly(projects.anvilApi)
	compileOnly(projects.anvilEnvironment.provisioning.provisioningArtifact.artifactApi)

	testImplementation(projects.anvilApi)
	testImplementation(projects.anvilEnvironment.cache)
	testImplementation(projects.anvilEnvironment.cache.cacheApi)
	testImplementation(projects.anvilEnvironment.provisioning.provisioningArtifact.artifactApi)
}

fixtures {
	installer()
}
