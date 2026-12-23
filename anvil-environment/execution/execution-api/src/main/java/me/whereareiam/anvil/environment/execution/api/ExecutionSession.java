package me.whereareiam.anvil.environment.execution.api;

import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

/**
 * Owns execution-specific resources shared by the processes of one scenario.
 */
public interface ExecutionSession extends AutoCloseable {
	/**
	 * Prepares endpoints and Java for a process without launching its executable JAR.
	 *
	 * @param request declaration and host staging directory
	 * @return execution target retained across process replacements
	 */
	@NotNull ProcessTarget prepare(@NotNull ProcessRequest request);

	/**
	 * Starts a JVM beside the session's processes, which it reaches at their
	 * {@link ProcessTarget#peerAddress() peer addresses}. The caller ends it; one that still runs when the session
	 * closes ends with the session.
	 *
	 * @param launch class path, main class, arguments and minimum Java version
	 * @return the started JVM, whose standard streams reach the caller, its error output apart from its output
	 * @throws IOException when it cannot be started
	 * @throws IllegalStateException when the environment runs an older Java than the launch needs
	 */
	@NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException;

	/**
	 * Releases the environment after process cleanup, including partially prepared resources and launched JVMs.
	 */
	@Override
	void close();
}
