import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import me.whereareiam.toolkit.shipshape.rule.flow.FlowRules
import me.whereareiam.toolkit.shipshape.rule.language.LanguageRules
import me.whereareiam.toolkit.shipshape.rule.packages.PackageRules
import me.whereareiam.toolkit.shipshape.rule.size.SizeRules
import me.whereareiam.toolkit.shipshape.rule.tests.TestRules
import me.whereareiam.toolkit.shipshape.rule.types.TypeRules
import me.whereareiam.toolkit.versioning.extension.ToolkitVersioningExtension

plugins {
    base
    alias(libs.plugins.toolkit.shipshape)
    alias(libs.plugins.toolkit.versioning)
    alias(libs.plugins.toolkit.architecture)
    alias(libs.plugins.toolkit.publish.maven) apply false
}

val projectVersion = extensions.getByType<ToolkitVersioningExtension>().apply {
    defaultVersion.set(providers.gradleProperty("anvilVersion"))
}.resolvedVersion().get()

allprojects {
	group = "me.whereareiam.anvil"
	version = projectVersion
}

// Anvil is held to the general rules of the standard. The categories below still have breaches, so their tasks warn
// with what is wrong instead of failing the build; once a category has none, its defer fails until it is removed.
shipshape {
	defer(FlowRules.CATEGORY, "The MCProtocolLib worker and the process capabilities still branch through ladders and else-if chains")
	defer(LanguageRules.CATEGORY, "Execution and provisioning still catch every exception and leave nullability unstated")
	defer(PackageRules.CATEGORY, "The MCProtocolLib library has packages of over seven files, capabilities packages of one")
	defer(SizeRules.CATEGORY, "Translations and execution classes take too many parameters and collaborators, some are too large")
	defer(TestRules.CATEGORY, "Live suites and library tests are named after methods, some sleep, and some modules have no tests")
	defer(TypeRules.CATEGORY, "Closed sets such as operations, states and kinds are still compared as text, and values still pass as Object")
}

// Test projects are named after what they test, such as tests:server, so they get a group of their own.
project(":anvil-testkit").allprojects {
	group = "me.whereareiam.anvil.testkit"
}

// Gradle conflates projects with equal group:name in dependency resolution and composite substitution.
gradle.projectsEvaluated {
	val clashes = allprojects.groupBy { "${it.group}:${it.name}" }.filterValues { it.size > 1 }
	if (clashes.isNotEmpty())
		throw GradleException("Projects must have unique group:name coordinates: " + clashes.entries
			.joinToString("; ") { (coordinates, projects) -> "$coordinates is shared by ${projects.map { it.path }}" })
}

val productProjects = subprojects
val fixtureRepository = layout.buildDirectory.dir("gradle-fixtures/repository")
val prepareFixtures = tasks.register("prepareGradleFixtureRepository") {
	group = "verification"
	description = "Publishes framework artifacts for independent Gradle consumer tests."
}
val fixtureBuild = gradle.includedBuilds.singleOrNull { it.name == "anvil-test-fixtures" }
val conventionBuilds = gradle.includedBuilds.filter { it.name == "build-logic" || it.name == "build-logic-settings" }

tasks.named("build") {
	dependsOn(productProjects.map { project ->
		project.tasks.matching { task -> task.name == "build" }
	})
	fixtureBuild?.let { dependsOn(it.task(":build")) }
}

// The conventions' own tests verify segment naming, release data, linkage and the library layout.
tasks.named("check") {
	dependsOn(conventionBuilds.map { it.task(":check") })
}

listOf("publish", "publishToMavenLocal").forEach { operation ->
	tasks.register(operation) {
		group = "publishing"
		dependsOn(productProjects.map { project ->
			project.tasks.matching { task -> task.name == operation }
		})
	}
}

allprojects {
	pluginManager.withPlugin("maven-publish") {
		extensions.configure<PublishingExtension> {
			repositories.maven {
				name = "anvilTest"
				url = fixtureRepository.get().asFile.toURI()
			}
		}

		val publications = tasks.withType<PublishToMavenRepository>()
			.matching { task -> task.name.endsWith("ToAnvilTestRepository") }
		prepareFixtures.configure { dependsOn(publications) }
		publications.configureEach {
			mustRunAfter(rootProject.tasks.named("clean"))
		}
	}
}
