plugins {
	id("module-assembly")
	id("module-java-legacy")
	id("packaging-shaded-jar")
	id("packaging-version-stamp")
}

architecture {
	sharedApis = setOf(projects.anvilProcess.processAgent.agentApi.path)
}

description = "Agent runtime that platform agents embed: the endpoint, its contracts and the shared operations"

toolkitPublish {
	artifactId.set("agent")
}

dependencies {
	// Not embedded: each platform agent brings Jackson the way its platform loads libraries.
	implementation(libs.jackson.databind)

	embedded(projects.anvilProcess.processAgent.agentApi) { isTransitive = false }
	embedded(projects.anvilProcess.processAgent.agentServer.serverApi) { isTransitive = false }
	embedded(projects.anvilProcess.processAgent.agentServer.serverCommon) { isTransitive = false }
}
