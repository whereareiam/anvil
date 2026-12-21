plugins {
	id("module-java")
}

// Every path it resolves below a directory of its own is confined through the environment's one PathConfinement, and an
// inspection that fails reports the end of Java's output through the environment's one OutputTail.
architecture {
	sharedApis = setOf(projects.anvilEnvironment.environmentPaths.path, projects.anvilEnvironment.environmentOutput.path)
}

dependencies {
	implementation(projects.anvilEnvironment.environmentOutput)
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
