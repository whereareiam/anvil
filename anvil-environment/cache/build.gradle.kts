plugins {
	id("module-java")
	id("packaging-publication")
}

// Every path it resolves below a directory of its own is confined through the environment's one PathConfinement.
architecture {
	sharedApis = setOf(projects.anvilEnvironment.environmentPaths.path)
}

description = "Filesystem cache entries and staged publication for Anvil environments"

toolkitPublish {
	artifactId.set("cache-filesystem")
}

dependencies {
	api(projects.anvilEnvironment.cache.cacheApi)

	implementation(projects.anvilEnvironment.environmentPaths)

	testImplementation(projects.anvilEnvironment.cache.cacheApi)
}
