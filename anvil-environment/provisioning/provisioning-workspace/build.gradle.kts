plugins {
	id("module-java")
}

// Every path it resolves below a directory of its own is confined through the environment's one PathConfinement.
architecture {
	sharedApis = setOf(projects.anvilEnvironment.environmentPaths.path)
}

description = "Workspace preparation, persistence, snapshots, and cleanup for Anvil"

dependencies {
	implementation(projects.anvilEnvironment.environmentPaths)

	compileOnly(projects.anvilApi)
	compileOnly(projects.anvilEnvironment.provisioning.provisioningWorkspace.workspaceApi)

	testImplementation(projects.anvilApi)
	testImplementation(projects.anvilEnvironment.cache)
	testImplementation(projects.anvilEnvironment.cache.cacheApi)
	testImplementation(projects.anvilEnvironment.provisioning.provisioningWorkspace.workspaceApi)
}
