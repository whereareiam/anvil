package me.whereareiam.anvil.buildlogic.repository

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RegistryDeclarationsTest {
	private val registry = "maven(\"${RegistryDeclarations.REGISTRY}\")"
	private val group = "includeGroupAndSubgroups(\"${RegistryDeclarations.GROUP}\")"

	@Test
	fun `accepts the registry in an exclusive block for the group`() {
		assertEquals(emptyList<Int>(), RegistryDeclarations.breaches("""
			repositories {
				exclusiveContent {
					forRepositories(mavenLocal(), $registry { name = "registry" })
					filter { $group }
				}
				gradlePluginPortal()
			}
		""".trimIndent()))
	}

	@Test
	fun `finds a registry that only filters its own content`() {
		assertEquals(listOf(3), RegistryDeclarations.breaches("""
			repositories {
				gradlePluginPortal()
				$registry { content { $group } }
			}
		""".trimIndent()))
	}

	@Test
	fun `finds a registry behind an exclusive block of another group or after the block`() {
		assertEquals(listOf(2, 6), RegistryDeclarations.breaches("""
			exclusiveContent {
				forRepository { $registry }
				filter { includeGroup("com.example") }
			}
			exclusiveContent { filter { $group } }
			$registry
		""".trimIndent()))
	}
}
