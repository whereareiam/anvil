package me.whereareiam.anvil.platform.planning;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.distribution.model.Sha256;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Brings the JAR of a process's distribution to the workbench and checks its content. This is the only place that does
 * so, whatever the platform, so a declared SHA-256 holds for a platform that knows nothing of it.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class DistributionJars {
	private final @NotNull PlatformArtifactSource artifacts;

	/**
	 * Hands a process's local JAR to the workbench.
	 *
	 * @param declaration declaration that names a local JAR
	 * @return the JAR on the workbench
	 * @throws PlatformException when the JAR does not exist or has another SHA-256 than the declared one
	 * @throws IOException when the JAR cannot be read
	 */
	@NotNull Path stored(@NotNull MinecraftProcess declaration) throws IOException {
		Path jar = declaration.distribution().localJar().toAbsolutePath().normalize();
		if (!Files.isRegularFile(jar))
			throw new PlatformException("The JAR of process '" + declaration.name() + "' does not exist: " + jar);

		requireDeclaredContent(declaration, jar);

		return artifacts.store(jar);
	}

	private void requireDeclaredContent(MinecraftProcess declaration, Path jar) throws IOException {
		Sha256 declared = declared(declaration);
		if (declared == null) return;

		Sha256 actual = Sha256.of(jar);
		if (!actual.equals(declared))
			throw new PlatformException("The JAR of process '" + declaration.name() + "' has SHA-256 " + actual
					+ ", not the declared " + declared + ": " + jar);
	}

	/**
	 * Downloads the JAR a provider located, unless the cache holds it. It is checked against the declared SHA-256, or
	 * else the one its publisher names.
	 *
	 * @param declaration declaration that selects the build
	 * @param remote where the build's JAR is
	 * @return the JAR on the workbench
	 * @throws PlatformException when the publisher names another SHA-256 than the declaration, or one that is none
	 */
	@NotNull Path downloaded(@NotNull MinecraftProcess declaration, @NotNull RemoteDistribution remote) {
		Sha256 declared = declared(declaration);
		Sha256 published = published(remote);
		if (declared != null && published != null && !declared.equals(published))
			throw new PlatformException(remote.description() + " is published with SHA-256 " + published
					+ ", but process '" + declaration.name() + "' declares " + declared);

		Sha256 expected = declared == null ? published : declared;

		return artifacts.obtain(remote.uri(), remote.destination(), expected == null ? null : expected.toString());
	}

	private @Nullable Sha256 declared(MinecraftProcess declaration) {
		String sha256 = declaration.distribution().sha256();
		return sha256 == null ? null : Sha256.parse(sha256);
	}

	private @Nullable Sha256 published(RemoteDistribution remote) {
		if (remote.sha256() == null) return null;

		try {
			return Sha256.parse(remote.sha256());
		} catch (IllegalArgumentException malformed) {
			throw new PlatformException(remote.description() + " is published with an invalid SHA-256", malformed);
		}
	}
}
