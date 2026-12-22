package me.whereareiam.anvil.platform.neoforge;

import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.distribution.model.PlatformInstallerCommand;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * One NeoForge release in the cache: its installer and the server the installer produces. The server is installed
 * through {@link PlatformArtifactSource#install}, which runs the installer this describes once for scenarios that
 * prepare the release at once and publishes the server only when it is complete.
 */
final class NeoForgeInstallation {
	private static final String SERVER_JAR = "server.jar";
	private static final Set<String> INSTALLER_OUTPUT = Set.of(SERVER_JAR, "installer.jar.log");

	@Getter(AccessLevel.PACKAGE)
	private final @NotNull Path directory;
	private final Path server;

	NeoForgeInstallation(@NotNull Path directory) {
		this.directory = directory;
		this.server = directory.resolve("server");
	}

	/**
	 * The starter JAR that launches the installed server from a workspace holding the linked server files.
	 */
	@NotNull Path serverJar() {
		return server.resolve(SERVER_JAR);
	}

	/**
	 * Installs the server unless it is installed. The installer downloads the Minecraft server and NeoForge's
	 * libraries itself.
	 */
	void install(@NotNull Path installer, @NotNull PlatformArtifactSource artifacts) {
		artifacts.install(server, PlatformInstallerCommand.builder()
				.name("NeoForge installer")
				.installer(installer)
				.argument("--install-server").argument(PlatformInstallerCommand.STAGING)
				.argument("--server-starter")
				.product(SERVER_JAR)
				.build());
	}

	/**
	 * Links the installed server files, such as {@code libraries} and the run scripts the starter JAR reads,
	 * into a process workspace. Files that already exist are kept, so a restart links nothing again.
	 */
	void linkInto(@NotNull Path workspace) throws IOException {
		if (!Files.isDirectory(server)) throw new PlatformException("NeoForge server is not installed: " + server);

		List<Path> files;
		try (Stream<Path> tree = Files.walk(server)) {
			files = tree.filter(Files::isRegularFile)
					.filter(file -> !INSTALLER_OUTPUT.contains(server.relativize(file).toString()))
					.toList();
		}

		for (Path file : files) {
			Path target = workspace.resolve(server.relativize(file).toString());
			if (Files.exists(target)) continue;

			Files.createDirectories(target.getParent());
			link(file, target);
		}
	}

	private void link(Path file, Path target) throws IOException {
		try {
			Files.createLink(target, file);
		} catch (UnsupportedOperationException | IOException unsupported) {
			Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES);
		}
	}
}
