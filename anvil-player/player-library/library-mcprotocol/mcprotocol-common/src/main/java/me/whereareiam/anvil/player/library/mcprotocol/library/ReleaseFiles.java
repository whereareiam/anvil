package me.whereareiam.anvil.player.library.mcprotocol.library;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.library.ProtocolArtifactResolver;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.model.ReleaseDefinition;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * The files a release's worker runs with, cached under {@code <cache>/protocol/mcprotocol/<sha256>/<file>}. Releases
 * share most of their files, so each is kept under its checksum and downloaded once for all of them.
 */
@RequiredArgsConstructor
final class ReleaseFiles {
	private final @NotNull Path cacheDirectory;
	private final @NotNull ProtocolArtifactResolver artifacts;

	/**
	 * Returns a release's files, downloading those the cache lacks.
	 */
	@NotNull List<Path> obtain(@NotNull ReleaseDefinition definition) {
		Path directory = cacheDirectory.resolve("protocol")
				.resolve(McProtocolClient.LIBRARY_ID);

		return definition.artifacts().stream()
				.map(artifact -> artifacts.resolve(artifact.url(),
						directory.resolve(artifact.sha256()).resolve(artifact.fileName()), artifact.sha256()))
				.toList();
	}
}
