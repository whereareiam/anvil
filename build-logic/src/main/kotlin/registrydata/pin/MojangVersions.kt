package me.whereareiam.anvil.buildlogic.registrydata.pin

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import me.whereareiam.anvil.buildlogic.download.Checksums
import me.whereareiam.anvil.buildlogic.download.HttpReader
import org.gradle.api.GradleException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration

/**
 * Reads Mojang's version manifest for `pinRegistryData`: the server JAR of a Minecraft version, and the JAR itself.
 * Only server JARs are ever downloaded through it, never a client. The ordinary build never reads through it.
 *
 * @param manifest the version manifest, Mojang's by default; tests point it at another server
 */
class MojangVersions(
	private val manifest: URI = URI("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"),
) : AutoCloseable {
	private val json = ObjectMapper()
	private val http = HttpReader()
	private val versions: JsonNode by lazy {
		val versions = json(manifest, "the version manifest").path("versions")
		if (!versions.isArray) throw GradleException("Mojang's version manifest $manifest lists no versions")
		versions
	}

	/**
	 * Finds the server JAR of [version].
	 *
	 * @throws GradleException when the manifest has no such version or the version no server
	 */
	fun server(version: String): ServerJar {
		val entry = versions.firstOrNull { it.path("id").asText() == version }
			?: throw GradleException("Mojang's version manifest has no Minecraft $version")
		val server = json(URI(entry.path("url").asText()), "Minecraft $version").path("downloads").path("server")
		val sha1 = server.path("sha1").asText("")
		val url = server.path("url").asText("")
		if (sha1.isEmpty() || url.isEmpty()) throw GradleException("Mojang's Minecraft $version has no server download")

		return ServerJar(version, URI(url), sha1)
	}

	/**
	 * Downloads [jar] to [file] unless the file already holds it, and checks its SHA-1.
	 *
	 * @throws GradleException when the download fails or its bytes differ from the pinned SHA-1
	 */
	fun download(jar: ServerJar, file: File) {
		if (file.isFile && Checksums.sha1(file) == jar.sha1) return

		file.parentFile.mkdirs()
		val partial = File(file.parentFile, "${file.name}.part")
		read(jar.url, "the server of Minecraft ${jar.version}") { body ->
			Files.copy(body, partial.toPath(), StandardCopyOption.REPLACE_EXISTING)
		}
		val sha1 = Checksums.sha1(partial)
		if (sha1 != jar.sha1) {
			partial.delete()
			throw GradleException("The server of Minecraft ${jar.version} from ${jar.url} has the SHA-1 $sha1, not the pinned ${jar.sha1}")
		}
		Files.move(partial.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
	}

	override fun close() = http.close()

	private fun json(url: URI, subject: String): JsonNode = read(url, subject) { json.readTree(it) }

	private fun <T> read(url: URI, subject: String, read: (InputStream) -> T): T = try {
		http.get(url, Duration.ofMinutes(5)) { status, body ->
			if (status != 200) throw GradleException("Mojang does not serve $subject: $url answered $status")
			read(body)
		}
	} catch (exception: IOException) {
		throw GradleException("Could not read $subject from $url: ${exception.message}", exception)
	}

	/**
	 * The server JAR of one Minecraft version.
	 *
	 * @property version the Minecraft version
	 * @property url where Mojang serves it
	 * @property sha1 its SHA-1, as the version's manifest names it
	 */
	data class ServerJar(val version: String, val url: URI, val sha1: String)
}
