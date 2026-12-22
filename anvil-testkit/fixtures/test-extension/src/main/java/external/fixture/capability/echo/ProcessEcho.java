package external.fixture.capability.echo;

import me.whereareiam.anvil.api.process.ProcessCapability;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;

/**
 * Calls the owning process's native fixture operation without a simulated player.
 */
public interface ProcessEcho extends ProcessCapability {
	/**
	 * Returns the response from this process's native fixture handler.
	 *
	 * @param value request text
	 * @return handler response
	 */
	@NotNull String echo(@NotNull String value);

	/**
	 * Changes the native handler's prefix through an operation without a response payload.
	 *
	 * @param value prefix used by later echo requests in this process generation
	 */
	void prefix(@NotNull String value);

	/**
	 * Reads the native handler's prefix through an operation without a request payload.
	 *
	 * @return prefix used by this process generation
	 */
	@NotNull String prefix();

	/**
	 * Hands the process's server thread work that holds it, without waiting for it, on a platform whose native server
	 * is an {@link java.util.concurrent.Executor}, as NeoForge's is. The process prints {@code anvil:held} once the
	 * thread is free again.
	 *
	 * @param duration how long the server thread is held
	 */
	void hold(@NotNull Duration duration);
}
