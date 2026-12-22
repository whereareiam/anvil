package me.whereareiam.anvil.engine.config;

import org.jetbrains.annotations.NotNull;

/**
 * Names the process-property contract used by Gradle, JUnit, and command-line tooling.
 * Property names remain separate from the immutable engine configuration; {@link EnginePropertiesMapper} reads
 * properties into {@link me.whereareiam.anvil.api.engine.config.EngineOptions}.
 */
public final class EngineProperties {
	/**
	 * Default execution-provider identifier.
	 */
	public static final String EXECUTION_PROPERTY = "anvil.execution";

	/**
	 * Default protocol-library identifier for simulated players.
	 */
	public static final String PROTOCOL_LIBRARY_PROPERTY = "anvil.protocolLibrary";

	/**
	 * Prefix for additional protocol-library release data files, followed by the library identifier.
	 */
	public static final String PROTOCOL_RELEASES_PROPERTY_PREFIX = "anvil.protocolReleases.";

	/**
	 * Default support policy: {@code lenient} or {@code strict}, case-insensitive.
	 */
	public static final String SUPPORT_POLICY_PROPERTY = "anvil.supportPolicy";

	/**
	 * Requested Java feature version.
	 */
	public static final String JAVA_VERSION_PROPERTY = "anvil.java.version";

	/**
	 * Requested Java vendor distribution.
	 */
	public static final String JAVA_DISTRIBUTION_PROPERTY = "anvil.java.distribution";

	/**
	 * Requested Java release.
	 */
	public static final String JAVA_RELEASE_PROPERTY = "anvil.java.release";

	/**
	 * Explicit local Java installation directory.
	 */
	public static final String JAVA_HOME_PROPERTY = "anvil.java.home";

	/**
	 * Explicit local Java executable.
	 */
	public static final String JAVA_EXECUTABLE_PROPERTY = "anvil.java.executable";

	/**
	 * URI of an explicit Java runtime archive.
	 */
	public static final String JAVA_ARCHIVE_URI_PROPERTY = "anvil.java.archive.uri";

	/**
	 * Required SHA-256 checksum of the explicit Java archive.
	 */
	public static final String JAVA_ARCHIVE_SHA256_PROPERTY = "anvil.java.archive.sha256";

	/**
	 * Whether missing Java runtimes may be downloaded.
	 */
	public static final String AUTO_DOWNLOAD_JAVA_PROPERTY = "anvil.java.download";

	/**
	 * Shared cache directory.
	 */
	public static final String CACHE_DIRECTORY_PROPERTY = "anvil.cacheDir";

	/** Local account store directory. */
	public static final String ACCOUNTS_DIRECTORY_PROPERTY = "anvil.accountsDir";

	/**
	 * Scenario workspace directory.
	 */
	public static final String WORK_DIRECTORY_PROPERTY = "anvil.workDir";

	/**
	 * Whether unsuccessful workspaces are retained.
	 */
	public static final String KEEP_FAILED_WORKSPACES_PROPERTY = "anvil.keepFailedWorkspaces";

	/**
	 * Prefix for named artifact paths supplied to the engine through JVM properties.
	 */
	public static final String ARTIFACT_PROPERTY_PREFIX = "anvil.artifact.";

	/**
	 * Restricts artifact resolution to previously acquired content and metadata.
	 */
	public static final String OFFLINE_PROPERTY = "anvil.offline";

	/**
	 * Resolves moving artifact selectors again.
	 */
	public static final String REFRESH_PROPERTY = "anvil.refresh";

	/**
	 * Maximum simultaneous artifact transfers.
	 */
	public static final String DOWNLOAD_PARALLELISM_PROPERTY = "anvil.downloadParallelism";

	/**
	 * Explicit Minecraft EULA acceptance.
	 */
	public static final String EULA_ACCEPTED_PROPERTY = "anvil.eula.accepted";

	/**
	 * Maximum concurrent preparation or startup operations.
	 */
	public static final String PARALLELISM_PROPERTY = "anvil.parallelism";

	/**
	 * Combined declared heaps permitted to start concurrently, in MiB.
	 */
	public static final String STARTUP_MEMORY_PROPERTY = "anvil.startupMemoryMegabytes";

	/**
	 * Processors each launched process may assume; omitted, each assumes all of the machine's.
	 */
	public static final String PROCESSORS_PROPERTY = "anvil.processors";

	/**
	 * Priority of launched processes: {@code normal} or {@code low}, case-insensitive.
	 */
	public static final String PROCESS_PRIORITY_PROPERTY = "anvil.processPriority";

	/**
	 * Default process startup timeout as an ISO-8601 duration.
	 */
	public static final String STARTUP_TIMEOUT_PROPERTY = "anvil.startupTimeout";

	/**
	 * Process shutdown timeout as an ISO-8601 duration.
	 */
	public static final String STOP_TIMEOUT_PROPERTY = "anvil.stopTimeout";

	/**
	 * Requests ANSI output from supporting platforms; false leaves their existing defaults unchanged.
	 */
	public static final String CONSOLE_COLORS_PROPERTY = "anvil.console.colors";

	/**
	 * What a test run does with a scenario the workbench cannot run: {@code skip}, the default, skips the test with
	 * the unmet requirements, and {@code strict} fails it, so that a run on an unsuitable workbench cannot pass
	 * with tests quietly left out.
	 */
	public static final String REQUIREMENTS_PROPERTY = "anvil.requirements";

	/**
	 * Paired workbench scenarios run on, or {@code local} for the engine's own machine.
	 */
	public static final String WORKBENCH_PROPERTY = "anvil.workbench";

	/**
	 * Directory holding the engine's workbench pairings, such as one a sync tool shares between machines.
	 */
	public static final String WORKBENCHES_PROPERTY = "anvil.workbenches";

	/**
	 * Comma-separated servers and proxies whose JVMs accept a debugger, or {@code *} for every one.
	 */
	public static final String DEBUG_PROPERTY = "anvil.debug";

	/**
	 * Whether debugged processes wait for a debugger before they start.
	 */
	public static final String DEBUG_SUSPEND_PROPERTY = "anvil.debug.suspend";

	/**
	 * Returns the property key for a protocol library's additional release data.
	 *
	 * @param library non-blank protocol-library identifier
	 * @return property key
	 */
	public static @NotNull String protocolReleasesProperty(@NotNull String library) {
		if (library.isBlank()) throw new IllegalArgumentException("Protocol library must not be blank");
		return PROTOCOL_RELEASES_PROPERTY_PREFIX + library;
	}

	/**
	 * Returns the property key for a named artifact.
	 *
	 * @param name non-blank artifact name
	 * @return property key
	 */
	public static @NotNull String artifactProperty(@NotNull String name) {
		if (name.isBlank()) throw new IllegalArgumentException("Artifact name must not be blank");
		return ARTIFACT_PROPERTY_PREFIX + name;
	}
}
