package me.whereareiam.anvil.buildlogic

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Runs a build as every functional test does and shows that it learns of edits by reading files, not from file events,
 * which can arrive after a test's next build started.
 */
class NestedBuildFunctionalTest {
	@TempDir
	lateinit var directory: File

	@Test
	fun `a build a test runs does not watch files`() {
		val project = TestProject(directory)
		project.write("settings.gradle.kts", "rootProject.name = \"nested\"")

		val result = project.run("help", "--info")

		assertTrue(result.output.contains("File system watching is inactive"), result.output)
	}
}
