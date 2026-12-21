package me.whereareiam.anvil.environment.provisioning.artifact.api;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * A vendor installer JAR that writes an installation into a directory it is given, such as NeoForge's or Fabric's
 * server installer, for {@link ArtifactResolver#install(Path, ArtifactInstallerCommand)} to run and publish.
 *
 * <pre>{@code
 * ArtifactInstallerCommand.builder()
 *         .name("NeoForge installer")
 *         .installer(installerJar)
 *         .argument("--install-server").argument(ArtifactInstallerCommand.STAGING)
 *         .argument("--server-starter")
 *         .product("server.jar")
 *         .build();
 * }</pre>
 */
@Value
@Builder
public class ArtifactInstallerCommand {
	/**
	 * The argument that stands for the staging directory the installer writes into.
	 */
	public static final String STAGING = "{staging}";

	/**
	 * What the installer is, as failures name it, such as {@code NeoForge installer}.
	 */
	@NotNull String name;

	/**
	 * The installer JAR, obtained into the cache before.
	 */
	@NotNull Path installer;

	/**
	 * The installer's program arguments, in which {@link #STAGING} stands for the staging directory.
	 */
	@NotNull
	@Singular
	List<String> arguments;

	/**
	 * The file, relative to the installation, without which the installation is incomplete.
	 */
	@NotNull String product;
}
