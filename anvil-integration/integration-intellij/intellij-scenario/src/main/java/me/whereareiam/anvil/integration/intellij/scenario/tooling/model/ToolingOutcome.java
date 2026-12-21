package me.whereareiam.anvil.integration.intellij.scenario.tooling.model;

import org.jetbrains.annotations.NotNull;

/**
 * Terminal result of a tooling launch, published once after every owned resource is released.
 */
public sealed interface ToolingOutcome {
	/**
	 * Reports whether the runner ended cleanly: it never started, or it exited with code zero.
	 */
	boolean cleanExit();

	/**
	 * Returns the runner exit code, or {@code 1} when the launch failed.
	 */
	int exitCode();

	/**
	 * The runner exited by itself without a stop request.
	 */
	record Finished(int exitCode) implements ToolingOutcome {
		@Override
		public boolean cleanExit() {
			return exitCode == 0;
		}
	}

	/**
	 * A stop was requested before the launch finished.
	 *
	 * @param runnerStarted whether the runner process had started
	 * @param exitCode runner exit code, or zero when it never started
	 */
	record Stopped(boolean runnerStarted, int exitCode) implements ToolingOutcome {
		@Override
		public boolean cleanExit() {
			return !runnerStarted || exitCode == 0;
		}
	}

	/**
	 * Preparation, the runner, cleanup, or a listener failed. Later failures are suppressed by the first.
	 */
	record Failed(@NotNull Throwable cause) implements ToolingOutcome {
		@Override
		public boolean cleanExit() {
			return false;
		}

		@Override
		public int exitCode() {
			return 1;
		}
	}
}
