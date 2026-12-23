package me.whereareiam.anvil.player.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.function.Function;

/**
 * Where one scenario's players run: what starts their libraries' workers beside the scenario's processes, and how
 * they reach those processes from there.
 */
@Value
@Builder
public class PlayerEnvironment {
	/**
	 * Starts worker JVMs where the scenario's processes run; they end with the scenario.
	 */
	@NotNull ProtocolWorkerLauncher workers;

	/**
	 * Returns where a worker reaches the game listener of a process, by process name.
	 */
	@NotNull Function<String, InetSocketAddress> workerAddresses;

	/**
	 * Whether the scenario's processes see a game connection's own source address, which lets players declare one; an
	 * execution that translates connections refuses it.
	 */
	boolean sourceAddressesPreserved;

	/**
	 * Whether a worker's loopback interface is that of the machine it runs on. Workers in containers have one of their
	 * own, so a remote on the machine's loopback cannot be reached from there.
	 */
	boolean machineLoopbackShared;
}
