package me.whereareiam.anvil.tooling.api.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Lifecycle of a foreground environment; RUNNING does not imply a JUnit test has passed.
 */
@Getter
@RequiredArgsConstructor
public enum SessionState {
	/**
	 * No environment has been selected.
	 */
	IDLE("idle"),
	/**
	 * Preparing or starting the whole environment or a selected component.
	 */
	STARTING("starting"),
	/**
	 * An environment is available for interaction; individual components can still be stopped.
	 */
	RUNNING("running"),
	/**
	 * Releasing the environment and its owned resources.
	 */
	STOPPING("stopping"),
	/**
	 * Environment execution and cleanup finished without a retained failure.
	 */
	STOPPED("stopped"),
	/**
	 * A lifecycle failure occurred; cleanup may still be required and diagnostics remain available.
	 */
	FAILED("failed");

	/**
	 * The word tooling clients and the terminal show for the constant.
	 */
	private final @NotNull String word;
}
