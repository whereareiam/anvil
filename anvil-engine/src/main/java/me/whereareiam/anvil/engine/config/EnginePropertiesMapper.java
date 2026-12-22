package me.whereareiam.anvil.engine.config;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.java.local.model.LocalJavaExecutable;
import me.whereareiam.anvil.api.java.local.model.LocalJavaHome;
import me.whereareiam.anvil.api.java.model.JavaArchive;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.java.model.JavaSource;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessScheduling;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Reads the process-property contract that {@link EngineProperties} names into immutable {@link EngineOptions}.
 * This is where the properties' text becomes typed options: truth values, durations, paths, the support policy and
 * the process priority are read once here, and every other part of Anvil sees only the options.
 *
 * <pre>{@code
 * EngineOptions options = EnginePropertiesMapper.fromSystemProperties();
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EnginePropertiesMapper {
	/**
	 * Reads a snapshot of the current process properties.
	 *
	 * @return immutable engine options
	 */
	public static @NotNull EngineOptions fromSystemProperties() {
		Properties snapshot = new Properties();
		snapshot.putAll(System.getProperties());
		return from(snapshot);
	}

	/**
	 * Decodes supplied properties without changing global process state.
	 * Java distribution, feature version, release, and installation are decoded as one selection.
	 *
	 * @param properties property representation
	 * @return immutable engine options
	 * @throws IllegalArgumentException if a Java version, boolean, timeout, or support policy is invalid
	 */
	public static @NotNull EngineOptions from(@NotNull Properties properties) {
		EngineOptions defaults = EngineDefaults.resolve(EngineOptions.builder().build());
		var builder = EngineOptions.builder()
				.executionProviderId(properties.getProperty(EngineProperties.EXECUTION_PROPERTY, defaults.executionProviderId()))
				.protocolLibrary(properties.getProperty(EngineProperties.PROTOCOL_LIBRARY_PROPERTY))
				.workbench(properties.getProperty(EngineProperties.WORKBENCH_PROPERTY))
				.debugProcesses(names(properties.getProperty(EngineProperties.DEBUG_PROPERTY)))
				.debugSuspend(booleanValue(properties, EngineProperties.DEBUG_SUSPEND_PROPERTY, false))
				.supportPolicy(supportPolicy(properties, defaults.supportPolicy()))
				.javaSelection(javaSelection(properties))
				.downloadJava(booleanValue(properties, EngineProperties.AUTO_DOWNLOAD_JAVA_PROPERTY, defaults.downloadJava()))
				.cacheDirectory(pathValue(properties, EngineProperties.CACHE_DIRECTORY_PROPERTY, defaults.cacheDirectory()))
				.accountsDirectory(pathValue(properties, EngineProperties.ACCOUNTS_DIRECTORY_PROPERTY, defaults.accountsDirectory()))
				.workDirectory(pathValue(properties, EngineProperties.WORK_DIRECTORY_PROPERTY, defaults.workDirectory()))
				.keepFailedWorkspaces(booleanValue(
						properties,
						EngineProperties.KEEP_FAILED_WORKSPACES_PROPERTY,
						defaults.keepFailedWorkspaces()
				))
				.offline(booleanValue(properties, EngineProperties.OFFLINE_PROPERTY, false))
				.refresh(booleanValue(properties, EngineProperties.REFRESH_PROPERTY, false))
				.downloadParallelism(positive(properties, EngineProperties.DOWNLOAD_PARALLELISM_PROPERTY, defaults.downloadParallelism()))
				.eulaAccepted(booleanValue(properties, EngineProperties.EULA_ACCEPTED_PROPERTY, defaults.eulaAccepted()))
				.processScheduling(processScheduling(properties, defaults.processScheduling()))
				.processTimeouts(processTimeouts(properties, defaults.processTimeouts()))
				.consoleColors(booleanValue(properties, EngineProperties.CONSOLE_COLORS_PROPERTY, defaults.consoleColors()));

		prefixedPaths(properties, builder);

		return builder.build();
	}

	private static ProcessScheduling processScheduling(Properties properties, ProcessScheduling defaults) {
		return ProcessScheduling.builder()
				.parallelism(positive(properties, EngineProperties.PARALLELISM_PROPERTY, defaults.parallelism()))
				.startupMemoryMegabytes(positive(
						properties,
						EngineProperties.STARTUP_MEMORY_PROPERTY,
						defaults.startupMemoryMegabytes()
				))
				.processors(optionalPositive(properties, EngineProperties.PROCESSORS_PROPERTY))
				.priority(processPriority(properties, defaults.priority()))
				.build();
	}

	private static ProcessTimeouts processTimeouts(Properties properties, ProcessTimeouts defaults) {
		return ProcessTimeouts.builder()
				.startup(durationValue(properties, EngineProperties.STARTUP_TIMEOUT_PROPERTY, defaults.startup()))
				.shutdown(durationValue(properties, EngineProperties.STOP_TIMEOUT_PROPERTY, defaults.shutdown()))
				.build();
	}

	/**
	 * Adds the named artifacts and protocol releases, whose names follow their property's prefix, in name order.
	 */
	private static void prefixedPaths(Properties properties, EngineOptions.EngineOptionsBuilder builder) {
		for (String name : properties.stringPropertyNames().stream().sorted().toList()) {
			if (name.startsWith(EngineProperties.ARTIFACT_PROPERTY_PREFIX)) {
				String artifact = name.substring(EngineProperties.ARTIFACT_PROPERTY_PREFIX.length());
				if (artifact.isBlank()) throw new IllegalArgumentException("Artifact name must not be blank");

				builder.artifact(artifact, Path.of(properties.getProperty(name)));
				continue;
			}
			if (!name.startsWith(EngineProperties.PROTOCOL_RELEASES_PROPERTY_PREFIX)) continue;

			String library = name.substring(EngineProperties.PROTOCOL_RELEASES_PROPERTY_PREFIX.length());
			if (library.isBlank()) throw new IllegalArgumentException("Protocol library must not be blank");
			builder.protocolRelease(library, Path.of(properties.getProperty(name)));
		}
	}

	private static JavaSelection javaSelection(Properties properties) {
		return JavaSelection.builder()
				.requirement(JavaRequirement.builder()
						.featureVersion(optionalPositive(properties, EngineProperties.JAVA_VERSION_PROPERTY))
						.distribution(properties.getProperty(EngineProperties.JAVA_DISTRIBUTION_PROPERTY))
						.release(properties.getProperty(EngineProperties.JAVA_RELEASE_PROPERTY))
						.build())
				.source(javaSource(properties))
				.build();
	}

	private static Integer optionalPositive(Properties properties, String key) {
		if (properties.getProperty(key) == null) return null;
		return positive(properties, key, 1);
	}

	private static JavaSource javaSource(Properties properties) {
		String home = properties.getProperty(EngineProperties.JAVA_HOME_PROPERTY);
		String executable = properties.getProperty(EngineProperties.JAVA_EXECUTABLE_PROPERTY);
		String archiveUri = properties.getProperty(EngineProperties.JAVA_ARCHIVE_URI_PROPERTY);
		String archiveSha256 = properties.getProperty(EngineProperties.JAVA_ARCHIVE_SHA256_PROPERTY);
		int selected = (home != null ? 1 : 0) + (executable != null ? 1 : 0) + (archiveUri != null || archiveSha256 != null ? 1 : 0);
		if (selected > 1) throw new IllegalArgumentException("Configure only one explicit Java source");

		if (home != null) return new LocalJavaHome(Path.of(home));
		if (executable != null) return new LocalJavaExecutable(Path.of(executable));
		if (archiveUri == null && archiveSha256 == null) return null;
		if (archiveUri == null || archiveSha256 == null)
			throw new IllegalArgumentException("Java archive URI and SHA-256 must be configured together");
		if (!archiveSha256.matches("[a-fA-F0-9]{64}"))
			throw new IllegalArgumentException("Java archive SHA-256 must contain 64 hexadecimal characters");

		return JavaArchive.builder().uri(URI.create(archiveUri)).sha256(archiveSha256).build();
	}

	private static SupportPolicy supportPolicy(Properties properties, SupportPolicy fallback) {
		String value = properties.getProperty(EngineProperties.SUPPORT_POLICY_PROPERTY);
		if (value == null) return fallback;

		for (SupportPolicy policy : SupportPolicy.values())
			if (policy.name().equalsIgnoreCase(value)) return policy;
		throw new IllegalArgumentException(EngineProperties.SUPPORT_POLICY_PROPERTY + " must be lenient or strict");
	}

	private static ProcessPriority processPriority(Properties properties, ProcessPriority fallback) {
		String value = properties.getProperty(EngineProperties.PROCESS_PRIORITY_PROPERTY);
		if (value == null) return fallback;

		for (ProcessPriority priority : ProcessPriority.values())
			if (priority.name().equalsIgnoreCase(value)) return priority;
		throw new IllegalArgumentException(EngineProperties.PROCESS_PRIORITY_PROPERTY + " must be normal or low");
	}

	private static int positive(Properties properties, String key, int fallback) {
		String value = properties.getProperty(key);
		int result = value == null ? fallback : Integer.parseInt(value);
		if (result < 1) throw new IllegalArgumentException(key + " must be positive");

		return result;
	}

	private static Duration durationValue(Properties properties, String key, Duration fallback) {
		String value = properties.getProperty(key);
		if (value == null) return fallback;

		try {
			Duration duration = Duration.parse(value);
			if (duration.isNegative() || duration.isZero()) throw new IllegalArgumentException(key + " must be positive");

			return duration;
		} catch (DateTimeParseException failure) {
			throw new IllegalArgumentException(key + " must be an ISO-8601 duration", failure);
		}
	}

	private static Path pathValue(Properties properties, String key, Path fallback) {
		String value = properties.getProperty(key);
		return value == null
				? fallback
				: Path.of(value);
	}

	private static List<String> names(String value) {
		if (value == null) return List.of();
		return Arrays.stream(value.split(",")).map(String::trim).filter(name -> !name.isEmpty()).toList();
	}

	private static boolean booleanValue(Properties properties, String key, boolean fallback) {
		String value = properties.getProperty(key);
		if (value == null) return fallback;

		return switch (value.toLowerCase(Locale.ROOT)) {
			case "true" -> true;
			case "false" -> false;
			default -> throw new IllegalArgumentException(key + " must be true or false");
		};
	}
}
