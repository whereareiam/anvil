import me.whereareiam.anvil.buildlogic.library.CheckReleaseIsolation
import me.whereareiam.anvil.buildlogic.library.LibraryRegistry
import me.whereareiam.anvil.buildlogic.library.LibraryRegistrySource
import me.whereareiam.anvil.buildlogic.library.ReleaseIsolationExtension

plugins {
	java
	id("module-java")
}

// A protocol library's common project, library-X/X-common, holds the worker shell, the provider and the worker host,
// which serve every release of the library. The build-libraries settings plugin fails a common project that does not
// apply this, and this fails a project that is not one.
val libraryId = providers.of(LibraryRegistrySource::class) {
	parameters.rootDirectory.set(isolated.rootProject.projectDirectory)
}.get().keys.singleOrNull { LibraryRegistry.commonProjectPath(it) == path } ?: throw GradleException(
	"$path applies module-library-common, but only a library's common project, such as "
		+ "${LibraryRegistry.commonProjectPath("mcprotocol")}, holds the classes every release of a library shares"
)

// Each release brings its own copy of the protocol library and the libraries it pins, so the common classes must not
// link against them; only the client segments, which the worker selects per release, may.
val releaseIsolation = extensions.create<ReleaseIsolationExtension>("releaseIsolation")
val isolation = tasks.register<CheckReleaseIsolation>("checkReleaseIsolation") {
	group = LifecycleBasePlugin.VERIFICATION_GROUP
	description = "Verifies that the $libraryId common classes reference nothing its releases bring in their closures."
	classes.from(sourceSets.main.map { it.output.classesDirs })
	packages.set(releaseIsolation.packages)
	report.set(layout.buildDirectory.file("reports/library/release-isolation.txt"))
}

tasks.named("check") {
	dependsOn(isolation)
}
