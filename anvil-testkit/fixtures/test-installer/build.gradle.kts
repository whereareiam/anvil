plugins {
	id("module-java")
}

description = "Small vendor installer stand-in used to verify how installations are run, published and reported"

tasks.jar {
	manifest.attributes["Main-Class"] = "me.whereareiam.anvil.testkit.fixtures.installer.TestInstaller"
}
