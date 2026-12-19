plugins {
	id("module-java")
}

description = "Small JVM process that reports a diagnostic line and fails, used to verify failure reporting"

tasks.jar {
	manifest.attributes["Main-Class"] = "me.whereareiam.anvil.testkit.fixtures.process.failing.FailingProcess"
}
