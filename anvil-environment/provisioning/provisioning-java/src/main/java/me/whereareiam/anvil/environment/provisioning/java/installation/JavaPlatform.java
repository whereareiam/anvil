package me.whereareiam.anvil.environment.provisioning.java.installation;

import lombok.Value;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.provisioning.java.type.ArchiveType;
import me.whereareiam.anvil.environment.provisioning.java.type.JavaArchitecture;
import me.whereareiam.anvil.environment.provisioning.java.type.Libc;
import me.whereareiam.anvil.environment.provisioning.java.type.OperatingSystem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The machine a downloaded JDK must run on, in the terms Java catalogs file their packages under.
 */
@Value
public class JavaPlatform {
	/** Where musl's dynamic loader lives on a Linux that uses it, such as Alpine. */
	private static final Path MUSL_LOADERS = Path.of("/lib");

	/**
	 * Operating system.
	 */
	@NotNull OperatingSystem os;

	/**
	 * Processor architecture.
	 */
	@NotNull JavaArchitecture architecture;

	/**
	 * C library a Linux JDK links against; {@code null} elsewhere, where catalogs file packages under no C library.
	 */
	@Nullable Libc libc;

	/**
	 * Archive the platform's packages ship as: ZIP on Windows, a gzip-compressed TAR elsewhere.
	 */
	@NotNull ArchiveType archiveType;

	/**
	 * Describes the machine this JVM runs on.
	 *
	 * @return the current platform
	 * @throws ProvisioningException when Anvil cannot download a JDK for this operating system or architecture
	 */
	public static @NotNull JavaPlatform current() {
		return of(System.getProperty("os.name", ""), System.getProperty("os.arch", ""), usesMusl());
	}

	/**
	 * Describes a machine from its Java system properties.
	 *
	 * @param osName the {@code os.name} property
	 * @param osArch the {@code os.arch} property
	 * @param musl whether a Linux machine links against musl instead of glibc
	 * @return the platform
	 * @throws ProvisioningException when Anvil cannot download a JDK for this operating system or architecture
	 */
	public static @NotNull JavaPlatform of(@NotNull String osName, @NotNull String osArch, boolean musl) {
		OperatingSystem os = OperatingSystem.of(osName);
		JavaArchitecture architecture = JavaArchitecture.of(osArch);
		return switch (os) {
			case LINUX -> new JavaPlatform(os, architecture, musl ? Libc.MUSL : Libc.GLIBC, ArchiveType.TAR_GZ);
			case WINDOWS -> new JavaPlatform(os, architecture, null, ArchiveType.ZIP);
			case MAC -> new JavaPlatform(os, architecture, null, ArchiveType.TAR_GZ);
		};
	}

	/**
	 * Names the platform in a path, so installations for different platforms never share a directory. Glibc is
	 * left out, which keeps the directories Linux installations had before the C library was told apart.
	 *
	 * @return {@code <os>-<architecture>}, followed by {@code -musl} on musl
	 */
	public @NotNull String key() {
		return os.word() + "-" + architecture.word() + (libc == Libc.MUSL ? "-" + Libc.MUSL.word() : "");
	}

	private static boolean usesMusl() {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux")) return false;
		try (var loaders = Files.list(MUSL_LOADERS)) {
			return loaders.anyMatch(path -> path.getFileName().toString().startsWith("ld-musl-"));
		} catch (IOException unreadable) {
			return false;
		}
	}
}
