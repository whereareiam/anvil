import me.whereareiam.anvil.buildlogic.module.neoForgeRelease

plugins {
	id("net.neoforged.moddev")
	id("module-assembly")
	id("packaging-shaded-jar")
	id("packaging-version-stamp")
}

description = "Anvil platform agent for NeoForge"

toolkitPublish {
	artifactId.set("platform-neoforge-agent")
}

// The agent compiles against the oldest NeoForge release that Anvil's version data lists and uses only names that
// later releases keep, so one mod JAR loads on every supported release.
neoForge {
	version = neoForgeRelease("1.21.1")

	// The tests compare the agent's descriptor with its @Mod annotation.
	addModdingDependenciesTo(sourceSets.test.get())
}

dependencies {
	compileOnly(projects.anvilApi)
	compileOnly(projects.anvilProcess.processAgent.agentServer.serverApi)
	compileOnly(projects.anvilProcess.processAgent.agentServer.serverNeoforgeApi)

	embedded(projects.anvilProcess.processAgent.agentServer) { isTransitive = false }
	// The services the agent offers the capabilities' NeoForge sides, which find them in the agent's own JAR.
	embedded(projects.anvilProcess.processAgent.agentServer.serverNeoforgeApi) { isTransitive = false }

	// Nested, not shaded, so NeoForge loads one Jackson for the agent and every mod.
	jarJar(libs.jackson.databind)
	jarJar(libs.jackson.core)
	jarJar(libs.jackson.annotations)

	testImplementation(projects.anvilApi)
	testImplementation(projects.anvilProcess.processAgent.agentServer.serverApi)
	testImplementation(libs.jackson.toml)
}

tasks.shadowJar {
	from(tasks.jarJar)
}

// NeoForge refuses a mod whose version does not start with a digit, which a pull request's build such as pr-167
// has. The mod version only identifies the agent in NeoForge's mod list, so those builds get a numeric prefix; the
// JAR manifest keeps the exact Anvil version.
val modVersion = provider { project.version.toString().let { if (it.first().isDigit()) it else "0.0.0-$it" } }

tasks.processResources {
	val version = modVersion
	inputs.property("modVersion", version)
	filesMatching("META-INF/neoforge.mods.toml") {
		expand("modVersion" to version.get())
	}
}
