package me.whereareiam.anvil.buildlogic.module

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class CheckNestedBuildsTest {
	@Test
	fun `a module whose tests create a runner must apply the plugin`() {
		val test = calling("org/gradle/testkit/runner/GradleRunner", "create")

		assertEquals(
			listOf("demo.PluginTest creates a GradleRunner; its module must apply id(\"me.whereareiam.toolkit.testkit\")"),
			CheckNestedBuilds.breaches(test, pluginApplied = false),
		)
		assertEquals(emptyList<String>(), CheckNestedBuilds.breaches(test, pluginApplied = true))
	}

	@Test
	fun `no test names a TestKit directory, whether or not its module applies the plugin`() {
		assertEquals(
			listOf("demo.PluginTest names a TestKit directory of its own; use the one the testkit plugin makes"),
			CheckNestedBuilds.breaches(calling("org/gradle/testkit/runner/GradleRunner", "withTestKitDir"), pluginApplied = true),
		)
	}

	@Test
	fun `accepts a class that runs no build`() {
		assertEquals(emptyList<String>(), CheckNestedBuilds.breaches(calling("demo/Factory", "create"), pluginApplied = false))
	}

	/**
	 * A class `demo.PluginTest` with one method that calls [method] of [owner].
	 */
	private fun calling(owner: String, method: String): ByteArray = ClassWriter(0).apply {
		visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "demo/PluginTest", null, "java/lang/Object", null)
		visitMethod(Opcodes.ACC_STATIC, "test", "()V", null, null).apply {
			visitCode()
			visitMethodInsn(Opcodes.INVOKESTATIC, owner, method, "()V", false)
			visitInsn(Opcodes.RETURN)
			visitMaxs(0, 0)
			visitEnd()
		}
		visitEnd()
	}.toByteArray()
}
