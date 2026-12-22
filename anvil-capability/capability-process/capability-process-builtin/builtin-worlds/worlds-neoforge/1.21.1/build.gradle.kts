import me.whereareiam.anvil.buildlogic.module.neoForgeRelease

plugins {
	id("net.neoforged.moddev")
	id("module-java")
	id("packaging-publication")
}

description = "NeoForge side of the built-in worlds capability for Minecraft 1.21.1 until 1.21.11"

toolkitPublish {
	artifactId.set("builtin-worlds-neoforge-1.21.1")
}

neoForge {
	version = neoForgeRelease("1.21.1")
}

dependencies {
	compileOnly(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinWorlds.worldsAgent)
	compileOnly(projects.anvilProcess.processAgent.agentServer.serverApi)

	testImplementation(projects.anvilCapability.capabilityProcess.capabilityProcessBuiltin.builtinWorlds.worldsAgent)
	testImplementation(projects.anvilProcess.processAgent.agentServer.serverApi)
}
