plugins {
	id("module-java")
}

// Every path it resolves below a directory of its own is confined through the environment's one PathConfinement.
architecture {
	sharedApis = setOf(projects.anvilEnvironment.environmentPaths.path)
}

dependencies {
	implementation(projects.anvilEnvironment.environmentPaths)
	implementation(libs.commons.compress)
	implementation(libs.jackson.databind)

	compileOnly(projects.anvilApi)
	compileOnly(projects.anvilEnvironment.provisioning.provisioningJava.javaApi)

	testImplementation(projects.anvilApi)
	testImplementation(projects.anvilEnvironment.cache)
	testImplementation(projects.anvilEnvironment.cache.cacheApi)
	testImplementation(projects.anvilEnvironment.provisioning.provisioningJava.javaApi)
}
