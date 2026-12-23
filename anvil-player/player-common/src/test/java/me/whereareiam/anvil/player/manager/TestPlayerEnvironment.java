package me.whereareiam.anvil.player.manager;

import me.whereareiam.anvil.player.model.PlayerEnvironment;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;

/**
 * Environments of scenarios whose libraries start no worker.
 */
public final class TestPlayerEnvironment {
	private TestPlayerEnvironment() {
	}

	/**
	 * Returns the environment of processes that run beside the players on the machine itself.
	 */
	public static @NotNull PlayerEnvironment machine() {
		return PlayerEnvironment.builder()
				.workers(launch -> { throw new AssertionError("Stub libraries start no worker"); })
				.workerAddresses(name -> InetSocketAddress.createUnresolved("127.0.0.1", 25565))
				.sourceAddressesPreserved(true)
				.machineLoopbackShared(true)
				.build();
	}

	/**
	 * Returns the environment of processes in containers, which players reach by name on their private network.
	 */
	public static @NotNull PlayerEnvironment containers() {
		return PlayerEnvironment.builder()
				.workers(launch -> { throw new AssertionError("Stub libraries start no worker"); })
				.workerAddresses(name -> InetSocketAddress.createUnresolved("p-" + name, 25565))
				.build();
	}
}
