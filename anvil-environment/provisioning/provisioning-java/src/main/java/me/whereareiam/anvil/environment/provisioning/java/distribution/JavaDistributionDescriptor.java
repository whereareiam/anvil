package me.whereareiam.anvil.environment.provisioning.java.distribution;

import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.environment.provisioning.java.api.model.JavaInstallation;
import org.jetbrains.annotations.NotNull;

/**
 * Describes a Java distribution supported by the automatic local provisioner.
 */
public interface JavaDistributionDescriptor {
	/**
	 * Stable distribution identifier used by {@link JavaRequirement}.
	 */
	@NotNull String id();

	/**
	 * Returns the Foojay catalog identifier used by this distribution.
	 */
	@NotNull String catalogId();

	/**
	 * Returns whether an inspected installation belongs to this distribution.
	 */
	boolean matches(@NotNull JavaInstallation installation);

	/**
	 * Returns whether the distribution publishes a package of every LTS release, so that a release another
	 * distribution lacks can be found in it.
	 */
	boolean publishesEveryLts();
}
