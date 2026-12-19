package me.whereareiam.anvil.environment.provisioning.java.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * An operating system Anvil downloads JDKs for, with the word Java catalogs file packages under.
 */
@Getter
@RequiredArgsConstructor
public enum OperatingSystem {
	/**
	 * Linux, with glibc or musl.
	 */
	LINUX("linux"),
	/**
	 * macOS.
	 */
	MAC("mac"),
	/**
	 * Windows.
	 */
	WINDOWS("windows");

	/**
	 * The word Java catalogs file the operating system's packages under.
	 */
	private final @NotNull String word;

	/**
	 * Reads the operating system from Java's {@code os.name} property.
	 *
	 * @param osName the {@code os.name} property, such as {@code Mac OS X} or {@code Windows 11}
	 * @return the operating system
	 * @throws ProvisioningException when Anvil cannot download a JDK for the operating system
	 */
	public static @NotNull OperatingSystem of(@NotNull String osName) {
		String value = osName.toLowerCase(Locale.ROOT);
		if (value.startsWith("windows")) return WINDOWS;
		if (value.contains("mac") || value.contains("darwin")) return MAC;
		if (value.contains("linux")) return LINUX;

		throw new ProvisioningException("Automatic Java provisioning does not support this operating system: " + osName);
	}
}
