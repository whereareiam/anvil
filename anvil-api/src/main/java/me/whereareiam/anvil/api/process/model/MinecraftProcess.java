package me.whereareiam.anvil.api.process.model;

import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.presentation.model.PresentationMetadata;
import me.whereareiam.anvil.api.process.type.ProcessLifetime;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Shared immutable configuration exposed to platform providers for one local Minecraft process.
 */
public interface MinecraftProcess {
	/**
	 * Returns the scenario-unique process name.
	 *
	 * @return process name
	 */
	@NotNull String name();

	/**
	 * Returns optional labels for tooling without changing the process name used for routing.
	 *
	 * @return presentation metadata, or null when none is supplied
	 */
	@Nullable PresentationMetadata metadata();

	/**
	 * Returns the platform-provider identifier.
	 *
	 * @return platform identifier
	 */
	@NotNull String platform();

	/**
	 * Returns the executable distribution selection.
	 *
	 * @return selected distribution
	 */
	@NotNull Distribution distribution();

	/**
	 * Returns process-specific Java requirements and installation source.
	 * Omitted members inherit independently from the scenario and engine selections.
	 *
	 * @return declared Java selection
	 */
	@NotNull JavaSelection javaSelection();

	/**
	 * Returns whether the process authenticates players with Mojang services.
	 *
	 * @return whether online mode is enabled
	 */
	boolean onlineMode();

	/**
	 * Returns how long the process keeps running. A process with {@link ProcessLifetime#ENGINE} is started once
	 * and serves one scenario after another, so it carries its files, its world and whatever its plugins
	 * remember from one scenario to the next.
	 *
	 * @return declared lifetime
	 */
	@NotNull ProcessLifetime lifetime();

	/**
	 * Returns the maximum heap size in MiB.
	 *
	 * @return maximum heap size
	 */
	int memoryMegabytes();

	/**
	 * Returns independent asset, cache, and cleanup declarations for the process workspace.
	 *
	 * @return workspace plan
	 */
	@NotNull WorkspacePlan workspace();

	/**
	 * Returns platform settings applied before Anvil-owned runtime values.
	 *
	 * @return platform settings
	 */
	@NotNull Map<String, String> settings();

	/**
	 * Returns the session server this process verifies online logins against instead of Mojang's.
	 * It is the base address whose {@code hasJoined} endpoint answers the verification, for example
	 * {@code http://127.0.0.1:25580/session/minecraft}. Planning refuses a platform that cannot be redirected.
	 *
	 * @return session server base address, or null to verify against Mojang
	 */
	@Nullable URI sessionServer();

	/**
	 * Returns additional JVM arguments.
	 *
	 * @return JVM arguments
	 */
	@NotNull List<String> jvmArguments();

	/**
	 * Returns the names of the listeners the process binds besides its game port, such as a plugin's own server
	 * that other processes of the scenario connect to. Anvil reserves a port for each and names it to every process
	 * through {@code ${anvil.process.<name>.host}} and {@code ${anvil.process.<name>.listener.<listener>}}; see
	 * {@link ProcessAddresses}.
	 *
	 * @return listener names, lowercase letters, digits and dashes
	 */
	@NotNull List<String> listeners();
}
