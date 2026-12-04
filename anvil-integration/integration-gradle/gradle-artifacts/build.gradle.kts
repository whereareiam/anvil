plugins {
	id("module-api")
}

description = "Tracked Gradle artifact inputs shared by Anvil JVM tasks and project export"

dependencies {
	api(libs.annotations)

	compileOnly(gradleApi())

	testImplementation(gradleApi())
}

// Gradle's ProjectBuilder defines classes in the test's class loader, which needs java.lang opened to it.
tasks.named<Test>("test") {
	jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
}
