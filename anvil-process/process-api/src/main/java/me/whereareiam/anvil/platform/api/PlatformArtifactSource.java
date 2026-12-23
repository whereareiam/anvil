package me.whereareiam.anvil.platform.api;

import me.whereareiam.anvil.platform.api.distribution.model.PlatformInstallerCommand;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.nio.file.Path;

/**
 * Obtains platform distribution artifacts and the metadata used to select them.
 * Providers own vendor selection and destination layout; acquisition policy is supplied externally.
 * Preparation obtains the JAR that a provider {@linkplain PlatformProvider#locate locates}, so a provider obtains only
 * what its platform needs besides it.
 *
 * <p>Paths it accepts as destinations and returns are the workbench's: they name files on the machine that runs
 * the process, below {@link me.whereareiam.anvil.platform.api.model.PlatformContext#cacheDirectory()}. A file of
 * the engine's own machine reaches the workbench through {@link #store(Path)}.</p>
 */
public interface PlatformArtifactSource {
	/**
	 * Obtains the selected platform artifact, verifying its checksum when supplied.
	 * An unsuccessful acquisition preserves previous destination contents.
	 *
	 * @param uri provider-selected distribution artifact
	 * @param destination provider-selected local artifact path
	 * @param sha256 expected content checksum, or null when the distribution permits an unpinned artifact
	 * @return prepared local artifact
	 */
	@NotNull Path obtain(@NotNull URI uri, @NotNull Path destination, @Nullable String sha256);

	/**
	 * Returns a platform installation in the cache, running the vendor installer when it is absent. Scenarios that
	 * prepare one destination at once, in this JVM or in others sharing the cache, install it once; the others wait
	 * and use the published installation. It is published as a whole after the installer exits successfully and has
	 * written its product, so an existing destination is complete, and a failed installation leaves nothing behind.
	 * A failure carries the last lines of the installer's output, so the reason reaches a build whose cache is
	 * discarded with it.
	 *
	 * @param destination provider-selected installation directory below the cache directory
	 * @param command     the installer to run into an empty staging directory
	 * @return installed directory
	 */
	@NotNull Path install(@NotNull Path destination, @NotNull PlatformInstallerCommand command);

	/**
	 * Reads platform catalog metadata according to the configured refresh/offline policy. An answer is kept, whatever
	 * its age, until a run refreshes it. Read what a scenario pins from a document that stays true, such as the one a
	 * vendor keeps per build: a list of builds lacks every build that came out after it was kept.
	 *
	 * @param uri provider-selected catalog document
	 * @return catalog content
	 * @throws me.whereareiam.anvil.api.exception.ProvisioningException when the document is not kept and cannot be
	 *         downloaded, such as one the vendor does not have, or any while offline
	 */
	@NotNull String read(@NotNull URI uri);

	/**
	 * Makes a file or directory of the engine's machine available to the process and returns where the workbench
	 * keeps it. Preparation stores a local distribution JAR before it asks the provider what to launch, so a provider
	 * stores only what else it takes from that machine. The default keeps it where it is, which is right when the
	 * process runs on the engine's machine.
	 *
	 * @param file existing file or directory on the engine's machine
	 * @return the same content on the workbench
	 */
	default @NotNull Path store(@NotNull Path file) {
		return file;
	}
}
