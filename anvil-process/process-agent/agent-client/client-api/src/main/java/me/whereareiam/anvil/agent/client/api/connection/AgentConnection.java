package me.whereareiam.anvil.agent.client.api.connection;

import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Low-level host-side connection to one authenticated platform agent.
 *
 * <p>Callers name an {@link AgentOperation}, which pairs its wire name with its request and response models; the
 * connection owns their serialization.
 * Engine and platform integrations use the typed {@link AgentClient} facade.</p>
 */
public interface AgentConnection extends AutoCloseable {
	/**
	 * Reports whether a connection is currently attached and locally open for requests.
	 * This is a local lifecycle snapshot, not a remote health check. A subsequent request
	 * can still fail if the connection closes or communication fails.
	 *
	 * @return whether requests can currently be attempted
	 */
	boolean available();

	/**
	 * Sends one operation and decodes its response as the operation's response model.
	 *
	 * @param operation request and response descriptor, whose name the agent dispatches on
	 * @param request request model, or {@code null} when the operation declares a {@link Void} request
	 * @param <Q> request type
	 * @param <R> response type
	 * @return decoded result, or {@code null} when the remote operation has no result
	 * @throws AgentUnavailableException when no open connection is available before the request
	 * @throws AgentException when communication or the remote operation fails
	 */
	<Q, R> @Nullable R request(@NotNull AgentOperation<Q, R> operation, @Nullable Q request);

	/**
	 * Closes the connection.
	 */
	@Override
	void close();
}
