package me.whereareiam.anvil.environment.provisioning.java.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * A processor architecture Anvil downloads JDKs for, with the word Java catalogs file packages under.
 */
@Getter
@RequiredArgsConstructor
public enum JavaArchitecture {
	/**
	 * 64-bit x86, which Java calls {@code amd64} or {@code x86_64}.
	 */
	X64("x64"),
	/**
	 * 64-bit ARM, which Java calls {@code aarch64} or {@code arm64}.
	 */
	AARCH64("aarch64");

	/**
	 * The word Java catalogs file the architecture's packages under.
	 */
	private final @NotNull String word;

	/**
	 * Reads the architecture from Java's {@code os.arch} property.
	 *
	 * @param osArch the {@code os.arch} property, such as {@code amd64} or {@code aarch64}
	 * @return the architecture
	 * @throws ProvisioningException when Anvil cannot download a JDK for the architecture
	 */
	public static @NotNull JavaArchitecture of(@NotNull String osArch) {
		return switch (osArch.toLowerCase(Locale.ROOT)) {
			case "amd64", "x86_64" -> X64;
			case "aarch64", "arm64" -> AARCH64;
			default -> throw new ProvisioningException("Unsupported Java architecture: " + osArch);
		};
	}
}
