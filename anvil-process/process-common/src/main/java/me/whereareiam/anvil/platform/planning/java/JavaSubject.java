package me.whereareiam.anvil.platform.planning.java;

import lombok.Value;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.planning.version.PlatformVersions;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The process Java is planned for: its declaration, its platform with that platform's version data, the platform
 * version it runs, and where its Java requirement comes from.
 */
@Value
class JavaSubject {
	/**
	 * The process declaration.
	 */
	@NotNull MinecraftProcess declaration;

	/**
	 * The process's platform provider.
	 */
	@NotNull PlatformProvider provider;

	/**
	 * The provider's version data.
	 */
	@NotNull PlatformVersions versions;

	/**
	 * The platform version, or null when the distribution carries none Anvil can assess.
	 */
	@Nullable MinecraftVersion version;

	/**
	 * Who declares the requirement the process inherits or declares itself.
	 */
	@NotNull String origin;

	/**
	 * Returns the process's name.
	 */
	@NotNull
	String name() {
		return declaration.name();
	}

	/**
	 * Names the platform and its version, such as {@code paper 1.21.11}.
	 */
	@NotNull
	String label() {
		return version == null ? provider.id() : provider.id() + " " + version;
	}

	/**
	 * Returns the support level of the platform version alone.
	 */
	@NotNull
	SupportLevel versionLevel() {
		return version == null ? SupportLevel.VERIFIED : versions.support(version);
	}

	/**
	 * Says who requested the Java.
	 */
	@NotNull
	String requestedBy() {
		return "requested by " + origin;
	}

	/**
	 * Tells where an inherited request can be overridden, or nothing when the process declares its own.
	 */
	@NotNull
	String overrideHint() {
		if (declaration.javaSelection().requirement() != null) return "";

		return " The request comes from " + origin + " and applies to every process without its own Java "
				+ "requirement; declare a JavaRequirement on process '" + name() + "' to override it.";
	}
}
