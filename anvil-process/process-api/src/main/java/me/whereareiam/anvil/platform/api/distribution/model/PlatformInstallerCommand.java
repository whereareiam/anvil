package me.whereareiam.anvil.platform.api.distribution.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * A platform vendor's installer JAR that writes the server into a directory it is given, such as NeoForge's or
 * Fabric's server installer, for {@link PlatformArtifactSource#install(Path, PlatformInstallerCommand)} to run and
 * publish. The provider only describes the installer; the artifact source runs it, keeps its output and reports
 * the end of that output when it fails.
 *
 * <pre>{@code
 * PlatformInstallerCommand.builder()
 *         .name("NeoForge installer")
 *         .installer(installerJar)
 *         .argument("--install-server").argument(PlatformInstallerCommand.STAGING)
 *         .argument("--server-starter")
 *         .product("server.jar")
 *         .build();
 * }</pre>
 */
@Value
@Builder
public class PlatformInstallerCommand {
	/**
	 * The argument that stands for the staging directory the installer writes into.
	 */
	public static final String STAGING = "{staging}";

	/**
	 * What the installer is, as failures name it, such as {@code NeoForge installer}.
	 */
	@NotNull String name;

	/**
	 * The installer JAR on the workbench, as {@link PlatformProvider#executable} receives it.
	 */
	@NotNull Path installer;

	/**
	 * The installer's program arguments, in which {@link #STAGING} stands for the staging directory.
	 */
	@NotNull
	@Singular
	List<String> arguments;

	/**
	 * The file, relative to the installation, without which the installation is incomplete, such as the server JAR.
	 */
	@NotNull String product;
}
