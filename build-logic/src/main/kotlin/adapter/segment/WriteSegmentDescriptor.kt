package me.whereareiam.anvil.buildlogic.adapter.segment

import me.whereareiam.anvil.buildlogic.adapter.SegmentName
import me.whereareiam.anvil.buildlogic.library.MinecraftVersion
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Writes `META-INF/anvil/segment.properties` into a segment's JAR, with `library`, `owner` (the side folder) and
 * `since`, which the worker reads to select one segment per owner before it checks that the segment's classes link.
 */
@CacheableTask
abstract class WriteSegmentDescriptor : DefaultTask() {
	/**
	 * Registered library id.
	 */
	@get:Input
	abstract val library: Property<String>

	/**
	 * Side folder holding the segment.
	 */
	@get:Input
	abstract val owner: Property<String>

	/**
	 * Minecraft version from which the segment applies.
	 */
	@get:Input
	abstract val since: Property<String>

	/**
	 * Resource root receiving `META-INF/anvil`.
	 */
	@get:OutputDirectory
	abstract val destination: DirectoryProperty

	@TaskAction
	fun write() {
		val segment = SegmentName(MinecraftVersion.parse(since.get()))
		val root = destination.get().asFile
		root.deleteRecursively()
		File(root, "META-INF/anvil").mkdirs()
		File(root, "META-INF/anvil/segment.properties").writeText(
			"library=${library.get()}\nowner=${owner.get()}\nsince=${segment.since}\n"
		)
	}
}
