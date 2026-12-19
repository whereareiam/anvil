package me.whereareiam.anvil.environment.provisioning.java.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * The archive a platform's JDK packages ship as, with the word Java catalogs file them under.
 */
@Getter
@RequiredArgsConstructor
public enum ArchiveType {
	/**
	 * A ZIP archive, as on Windows.
	 */
	ZIP("zip"),
	/**
	 * A gzip-compressed TAR archive, as on Linux and macOS.
	 */
	TAR_GZ("tar.gz");

	/**
	 * The word Java catalogs file the archive type under.
	 */
	private final @NotNull String word;
}
