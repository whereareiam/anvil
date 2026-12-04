plugins {
	id("module-java")
}

description = "Host provider of the built-in dialogs capability"

dependencies {
	compileOnly(projects.anvilApi)
	compileOnly(projects.anvilCapability.capabilityApi)
	compileOnly(projects.anvilCapability.capabilityPlayer.capabilityPlayerApi)
	compileOnly(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinCommands.commandsApi)
	compileOnly(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinDialogs.dialogsApi)
	compileOnly(projects.anvilEdition.editionJava.javaProtocol.protocolApi)
	compileOnly(projects.anvilPlayer.playerApi)

	testImplementation(projects.anvilApi)
	testImplementation(projects.anvilCapability.capabilityApi)
	testImplementation(projects.anvilCapability.capabilityPlayer.capabilityPlayerApi)
	testImplementation(testFixtures(projects.anvilCapability.capabilityPlayer.capabilityPlayerApi))
	testImplementation(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinCommands.commandsApi)
	testImplementation(projects.anvilCapability.capabilityPlayer.capabilityPlayerBuiltin.builtinDialogs.dialogsApi)
	testImplementation(projects.anvilEdition.editionJava.javaProtocol.protocolApi)
	testImplementation(projects.anvilPlayer.playerApi)
	testImplementation(testFixtures(projects.anvilPlayer.playerApi))
	testImplementation(libs.threeten.extra)
}
