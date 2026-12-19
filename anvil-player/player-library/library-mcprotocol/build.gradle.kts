plugins {
	id("module-library")
	id("module-assembly")
	id("packaging-shaded-root")
}

// Owning mcprotocol-api makes this family its own API family, so the protocol library API it implements and the
// worker kit it embeds are shared explicitly, and the Java Edition protocol its client segments translate, with the
// kit that dispatches it, is declared as a sibling family's API, as is environment-paths, which confines the stored
// accounts below their directory.
architecture {
	sharedApis = setOf(projects.anvilPlayer.playerApi.path, projects.anvilPlayer.playerWorker.path)
	dependsOnApis = setOf(
		projects.anvilEdition.editionJava.javaData.dataPacket.path,
		projects.anvilEdition.editionJava.javaData.dataRegistry.path,
		projects.anvilEdition.editionJava.javaProtocol.protocolApi.path,
		projects.anvilEdition.editionJava.javaProtocol.protocolJson.path,
		projects.anvilEdition.editionJava.javaProtocol.protocolWorker.path,
		projects.anvilEnvironment.environmentPaths.path,
	)
}

description = "Version-isolated MCProtocolLib clients and workers for Anvil"

toolkitPublish {
	artifactId.set("protocol-mcprotocol")
}

dependencies {
	api(projects.anvilPlayer.playerApi)

	implementation(projects.anvilEdition.editionJava.javaProtocol.protocolJson)
	implementation(projects.anvilEdition.editionJava.javaProtocol.protocolWorker)
	implementation(projects.anvilEnvironment.environmentPaths)
	implementation(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolApi)
	implementation(projects.anvilPlayer.playerWorker)
	implementation(libs.jackson.databind)
	implementation(libs.jackson.parameters)
	implementation(libs.jackson.toml)
	implementation(libs.minecraft.auth)
	implementation(libs.slf4j.api)
	implementation(libs.toolkit.linkage)

	embedded(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolCommon) { isTransitive = false }

	runtimeOnly(projects.anvilPlayer.playerLibrary.libraryMcprotocol.mcprotocolJava)
	runtimeOnly(libs.slf4j.simple)
}
