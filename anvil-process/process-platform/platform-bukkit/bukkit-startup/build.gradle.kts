plugins {
	id("module-assembly")
	id("module-java-legacy")
	id("packaging-shaded-jar")
	id("packaging-version-stamp")
}

description = "Java agent that repairs how old Paper and Spigot servers start"

toolkitPublish {
	artifactId.set("platform-bukkit-startup")
}

dependencies {
	compileOnly(libs.asm)

	embedded(libs.asm)

	testImplementation(libs.asm)
	testImplementation(libs.bukkit.spigot)
}

// The server starts with this JAR on its class path, where its own ASM comes first.
tasks.shadowJar {
	relocate("org.objectweb.asm", "me.whereareiam.anvil.agent.bukkit.startup.asm")
}

// The shaded JAR inherits this manifest.
tasks.named<Jar>("jar") {
	manifest.attributes["Premain-Class"] = "me.whereareiam.anvil.agent.bukkit.startup.StartupAgent"
}
