package me.whereareiam.anvil.player.api.library;

import me.whereareiam.anvil.player.api.library.model.WorkerLaunch;
import me.whereareiam.anvil.player.api.model.GameConnection;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

/**
 * Starts a protocol library's worker JVMs where one scenario's processes run, for example in a container on their
 * network, so that its players connect to them there and their game traffic never crosses to the engine's machine.
 * A worker reaches a process at its connection's {@link GameConnection#workerTarget() worker target}. The library
 * talks to the worker over the returned process's standard streams.
 */
public interface ProtocolWorkerLauncher {
	/**
	 * Starts a worker JVM.
	 *
	 * @param launch the worker's class path, main class, arguments and minimum Java version
	 * @return the started worker, owned by the caller, which ends with the scenario at the latest
	 * @throws IOException when the worker cannot be started
	 * @throws IllegalStateException when no Java runtime of the required version is available
	 */
	@NotNull Process launch(@NotNull WorkerLaunch launch) throws IOException;
}
