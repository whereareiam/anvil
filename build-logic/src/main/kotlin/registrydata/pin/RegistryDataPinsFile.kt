package me.whereareiam.anvil.buildlogic.registrydata.pin

import com.fasterxml.jackson.core.JacksonException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.dataformat.toml.TomlMapper
import org.gradle.api.GradleException
import java.io.File

/**
 * Reads and writes `registry-data.toml`, the pins of the registry data a module generates from the vanilla server's
 * data reports.
 *
 * The file has one `[[release]]` row per protocol: its `protocol` number, the `minecraft` version whose server reports
 * the registries, the `java` feature release to run that server on, and the `server` JAR's SHA-1 from Mojang's version
 * manifest, empty until `pinRegistryData` pins it. Protocols are unique across rows. The pin task owns `server` and
 * writes the file in the layout of [format].
 */
object RegistryDataPinsFile {
	/**
	 * The pins file in the module's directory.
	 */
	const val NAME = "registry-data.toml"

	/**
	 * Reads and validates [file].
	 *
	 * @throws GradleException when the file cannot be parsed or violates the schema
	 */
	fun read(file: File): RegistryDataPins {
		val document = try {
			TomlMapper().readTree(file)
		} catch (exception: JacksonException) {
			throw GradleException("${file.name} is not valid TOML: ${exception.originalMessage}", exception)
		}
		unknownFields(document, setOf("release"), file.name)
		val rows = document.path("release")
		if (!rows.isArray || rows.isEmpty) fail(file, "must declare at least one [[release]]")

		val releases = rows.mapIndexed { index, row -> release(file, row, "release #${index + 1}") }
		releases.groupingBy { it.protocol }.eachCount().filterValues { it > 1 }.keys
			.forEach { fail(file, "lists protocol $it more than once") }

		return RegistryDataPins(releases.sortedBy { it.protocol })
	}

	/**
	 * Formats [pins] as the file's content, with the explaining header and rows ordered by protocol.
	 *
	 * @param pinTask the path of the pin task, which the header tells how to run
	 */
	fun format(pins: RegistryDataPins, pinTask: String): String = buildString {
		append(header(pinTask))
		pins.releases.sortedBy { it.protocol }.forEach { release ->
			append("\n[[release]]\n")
			append("protocol = ${release.protocol}\n")
			append("minecraft = \"${release.minecraft}\"\n")
			append("java = ${release.java}\n")
			append("server = \"${release.server}\"\n")
		}
	}

	private fun header(pinTask: String): String = """
		# Registry data of every Minecraft release Anvil supports, generated from the data reports of the vanilla server
		# (reports/registries.json, each entry's key and protocol_id). Each [[release]] names one protocol, whose Minecraft
		# versions share their registries, the Minecraft version whose server reports them, the Java feature release that
		# server runs on, and the server JAR's SHA-1 from Mojang's version manifest. Only the server JAR is ever downloaded,
		# and only by the pin task; the ordinary build reads the committed data. checkRegistryDataReleases requires one row,
		# pinned and generated, for every protocol a protocol library release speaks.
		# Add a row with an empty server, or change a row's version, then run
		# ./gradlew $pinTask
		# which pins the server, runs its reports and rewrites the committed data. A pinned server never changes silently.
	""".trimIndent() + "\n"

	private fun release(file: File, row: JsonNode, position: String): RegistryDataPins.Release {
		if (!row.isObject) fail(file, "$position must be a table")
		unknownFields(row, setOf("protocol", "minecraft", "java", "server"), "${file.name} $position")
		val protocol = row.path("protocol")
		if (!protocol.isIntegralNumber || protocol.asInt() < 1) fail(file, "$position must name its protocol as a positive integer")
		val context = "protocol ${protocol.asInt()}"
		val java = row.path("java")
		if (!java.isIntegralNumber || java.asInt() < 8) fail(file, "$context must name the Java feature release its server runs on")
		val minecraft = row.path("minecraft")
		if (!minecraft.isTextual || minecraft.asText().isBlank()) fail(file, "$context must name its Minecraft version")
		val server = row.path("server").asText("")
		if (server.isNotEmpty() && !SHA1.matches(server)) fail(file, "$context server must be empty or 40 lower-case hex digits")

		return RegistryDataPins.Release(protocol.asInt(), minecraft.asText(), java.asInt(), server)
	}

	private fun unknownFields(node: JsonNode, known: Set<String>, context: String) {
		val unknown = node.fieldNames().asSequence().filterNot(known::contains).toList()
		if (unknown.isNotEmpty()) throw GradleException("$context has unknown fields $unknown; expected $known")
	}

	private fun fail(file: File, message: String): Nothing = throw GradleException("${file.name}: $message")

	private val SHA1 = Regex("""[0-9a-f]{40}""")
}
