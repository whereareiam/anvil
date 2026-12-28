import me.whereareiam.anvil.buildlogic.module.TestFileArgument

plugins {
	id("module-java")
	id("test-fixtures-consumer")
}

description = "Provider discovery, capability composition, and cross-module runtime integration tests"

dependencies {
	testImplementation(projects.anvilCapability.capabilityApi)
	testImplementation(projects.anvilCapability.capabilityDefault)
	testImplementation(projects.anvilLauncher)
	testImplementation(projects.anvilPlayer.playerApi)
	testImplementation(projects.anvilPlayer.playerCommon)
	testImplementation(projects.anvilProcess.processApi)
	testImplementation(testFixtures(projects.anvilProcess.processApi))
	testImplementation(testFixtures(projects.anvilProcess.processPlatform.platformCommon))

	// The launcher's shaded JAR carries the planner and the workspace files at runtime; tests only compile against them.
	testCompileOnly(projects.anvilEnvironment.provisioning.provisioningWorkspace)
	testCompileOnly(projects.anvilProcess.processCommon)

	testRuntimeOnly(projects.anvilEdition.editionJava.javaProtocol.protocolWorker)
	testRuntimeOnly(projects.anvilPlayer.playerLibrary.libraryMcprotocol)
	testRuntimeOnly(projects.anvilPlayer.playerWorker)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformBukkit.bukkitAgent)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformBukkit.bukkitStartup)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformBukkit.paperProvider)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformBukkit.spigotProvider)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformBungeecord.bungeecordProvider)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformNeoforge.neoforgeProvider)
	testRuntimeOnly(projects.anvilProcess.processPlatform.platformVelocity.velocityProvider)
}

fixtures {
	extension()
	brokenExtension()
	javaLibrary()
}

// The Java guide's table of Java versions per platform version must equal the providers' version data.
tasks.named<Test>("test") {
	jvmArgumentProviders.add(objects.newInstance<TestFileArgument>().apply {
		property.set("anvil.docs.javaGuide")
		file.set(layout.settingsDirectory.file("docs/content/building-blocks/environments/provisioning/java/index.md"))
	})
}
