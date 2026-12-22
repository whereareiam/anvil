package me.whereareiam.anvil.integration.intellij.gradle.model;

import lombok.Builder;
import lombok.Value;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;

/**
 * The IDE's Gradle settings that apply to preparation. Left empty, the build's wrapper runs with the inherited Java and
 * network access.
 */
@Value
@Builder
public class PreparationSettings {
	/**
	 * Gradle JVM selected in the IDE, or null to inherit the environment.
	 */
	@Nullable Path javaHome;

	/**
	 * Local Gradle installation selected instead of the wrapper, or null for the wrapper.
	 */
	@Nullable Path gradleHome;

	/**
	 * Whether the IDE runs Gradle in offline mode.
	 */
	boolean offline;
}
