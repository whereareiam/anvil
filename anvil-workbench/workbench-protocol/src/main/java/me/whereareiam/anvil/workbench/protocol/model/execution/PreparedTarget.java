package me.whereareiam.anvil.workbench.protocol.model.execution;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A process the workbench prepared, with the addresses execution assigned it.
 */
@Value
public class PreparedTarget implements WorkbenchAnswer {
	/**
	 * Handle of the target.
	 */
	@NotNull String handle;

	/**
	 * Where the engine reaches the process's game port.
	 */
	@NotNull InetSocketAddress address;

	/**
	 * Where its peers reach it.
	 */
	@NotNull InetSocketAddress peerAddress;

	/**
	 * Address it binds.
	 */
	@NotNull String bindAddress;

	/**
	 * Where the engine reaches its agent, or null when it runs none.
	 */
	@Nullable InetSocketAddress agentAddress;

	/**
	 * Port its agent binds.
	 */
	int agentPort;

	/**
	 * Address its agent binds, or null when it runs none.
	 */
	@Nullable String agentBindAddress;

	/**
	 * Why it runs no agent, or null when it does.
	 */
	@Nullable String noAgent;

	/**
	 * Where the engine reaches its listeners.
	 */
	@NotNull Map<String, InetSocketAddress> listeners;

	/**
	 * Where its peers reach its listeners.
	 */
	@NotNull Map<String, InetSocketAddress> peerListeners;

	/**
	 * Creates a prepared target.
	 *
	 * @param handle           handle of the target
	 * @param address          where the engine reaches the process's game port
	 * @param peerAddress      where its peers reach it
	 * @param bindAddress      address it binds
	 * @param agentAddress     where the engine reaches its agent, or null when it runs none
	 * @param agentPort        port its agent binds
	 * @param agentBindAddress address its agent binds, or null when it runs none
	 * @param noAgent          why it runs no agent, or null when it does
	 * @param listeners        where the engine reaches its listeners, by listener name; the target keeps a copy in the
	 *                         order given
	 * @param peerListeners    where its peers reach its listeners, by listener name; the target keeps a copy in the
	 *                         order given
	 */
	@Builder
	private PreparedTarget(
			@NotNull String handle,
			@NotNull InetSocketAddress address,
			@NotNull InetSocketAddress peerAddress,
			@NotNull String bindAddress,
			@Nullable InetSocketAddress agentAddress,
			int agentPort,
			@Nullable String agentBindAddress,
			@Nullable String noAgent,
			@NotNull Map<String, InetSocketAddress> listeners,
			@NotNull Map<String, InetSocketAddress> peerListeners
	) {
		this.handle = handle;
		this.address = address;
		this.peerAddress = peerAddress;
		this.bindAddress = bindAddress;

		this.agentAddress = agentAddress;
		this.agentPort = agentPort;
		this.agentBindAddress = agentBindAddress;
		this.noAgent = noAgent;
		this.listeners = Collections.unmodifiableMap(new LinkedHashMap<>(listeners));
		this.peerListeners = Collections.unmodifiableMap(new LinkedHashMap<>(peerListeners));
	}
}
