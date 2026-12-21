package me.whereareiam.anvil.integration.intellij.scenario.tooling.type;

import me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch;

/**
 * Lifecycle of one tooling launch. States only advance; {@link #STOPPING} may follow any earlier state.
 */
public enum LaunchState {
	/**
	 * Created but not yet scheduled.
	 */
	NEW,
	/**
	 * Scheduled and waiting for the previous launch's cleanup.
	 */
	WAITING,
	/**
	 * Running the build integration's preparation command.
	 */
	PREPARING,
	/**
	 * Runner process started; waiting for the protocol handshake.
	 */
	STARTING,
	/**
	 * Runner connected and accepting requests.
	 */
	READY,
	/**
	 * A stop was requested or a failure occurred; processes and files are being released.
	 */
	STOPPING,
	/**
	 * Processes ended and every owned file was released; {@link ToolingLaunch#outcome()} is complete.
	 */
	FINISHED
}
