package me.whereareiam.anvil.buildlogic.library

import org.gradle.api.Project
import org.gradle.api.file.RegularFile
import java.io.File

/**
 * The protocols the protocol libraries speak, which every kind of protocol-keyed data must cover: one row of the
 * data's pins file per protocol of a release in a library's `<id>-releases.toml`, and no row for a protocol no
 * release speaks. The data checks, such as `checkBlockDataReleases` and `checkRegistryDataReleases`, report what
 * [problems] finds.
 */
object LibraryProtocols {
	private const val MCPROTOCOL_RELEASES = "anvil-player/player-library/library-mcprotocol/mcprotocol-releases.toml"

	/**
	 * The release files of the protocol libraries in the build, such as `mcprotocol-releases.toml`.
	 *
	 * @param project the project whose check reads them
	 */
	fun releaseFiles(project: Project): List<RegularFile> =
		listOf(project.layout.settingsDirectory.file(MCPROTOCOL_RELEASES))

	/**
	 * Compares the protocols of a pins file's rows with the protocols of the library releases.
	 *
	 * @param pinsFile the pins file's name, such as `block-data.toml`, which each problem names
	 * @param rows the protocols the pins file lists
	 * @param releaseFiles the protocol libraries' release files
	 * @return one line per release whose protocol no row lists and per row no release speaks, empty when they agree
	 */
	fun problems(pinsFile: String, rows: Set<Int>, releaseFiles: Collection<File>): List<String> {
		val releases = releaseFiles.flatMap { file ->
			LibraryReleaseReader.read(file).map { it.protocol to "${file.name} ${it.version}" }
		}
		val unlisted = releases.filter { (protocol, _) -> protocol !in rows }
			.map { (protocol, release) -> "$release speaks protocol $protocol, which no row of $pinsFile lists" }
		val unknown = rows.filter { row -> releases.none { it.first == row } }
			.map { "$pinsFile lists protocol $it, which no protocol library release speaks" }

		return unlisted + unknown
	}
}
