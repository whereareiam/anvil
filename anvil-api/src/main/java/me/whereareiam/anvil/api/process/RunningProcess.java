package me.whereareiam.anvil.api.process;

import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.exception.CapabilityUnavailableException;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.type.ProcessState;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.UUID;

/**
 * Runtime view of one execution of a managed Minecraft server or proxy process.
 * Lifecycle state, listener address, workspace, and console describe this execution. Capabilities
 * belong to the logical process declared in the scenario: their instances remain shared across
 * replacement executions, although operations can be unavailable while a process restarts.
 * Capabilities are finalized with the scenario; subsequent lookup fails and availability checks
 * return false. Implementations that do not supply capabilities inherit empty lookup behavior.
 */
public interface RunningProcess extends CapabilityOwner<ProcessCapability> {
	/**
	 * Identifies this execution attempt independently of the logical process name and operating-system PID.
	 * The identifier remains unchanged for this handle; starting a replacement creates a new identifier.
	 * Identifiers are opaque and carry no ordering or restart-count meaning.
	 *
	 * @return execution-owned unique identifier shared by observations and snapshots
	 */
	@NotNull UUID executionId();

	/**
	 * Returns the scenario process name.
	 *
	 * @return process name
	 */
	@NotNull String name();

	/**
	 * Returns the player-facing listener address.
	 *
	 * @return listener address
	 */
	@NotNull InetSocketAddress address();

	/**
	 * Returns the files of the process's workspace, wherever the workbench running it keeps them. Restarts keep
	 * them; every generation of the process shares one workspace.
	 *
	 * @return workspace files
	 */
	@NotNull ProcessFiles files();

	/**
	 * Returns the lifecycle state of this process generation.
	 *
	 * @return lifecycle state
	 */
	@NotNull ProcessState state();

	/**
	 * Returns the process console for commands and output observations.
	 *
	 * @return process console
	 */
	@NotNull ProcessConsole console();

	/**
	 * Returns where the test reaches one of the process's {@link MinecraftProcess#listeners() listeners}.
	 *
	 * @param name the listener's name
	 * @return the listener's address on the host
	 * @throws IllegalArgumentException when the process declares no such listener
	 */
	default @NotNull InetSocketAddress listener(@NotNull String name) {
		throw new IllegalArgumentException("Process '" + name() + "' declares no listener '" + name + "'");
	}

	/**
	 * Returns whether this generation is {@link ScenarioProcesses#freeze(String) frozen}.
	 *
	 * @return whether the process is suspended
	 */
	default boolean frozen() {
		return false;
	}

	/**
	 * Resolves a capability belonging to this logical process.
	 * Availability depends on the installed providers and their requirements, such as an embedded
	 * agent. Supporting implementations share capability instances across process generations and
	 * reject lookup after scenario finalization. The default implementation supplies no capabilities.
	 *
	 * @param type public process capability interface
	 * @param <T> requested capability type
	 * @return scenario-owned capability for this logical process
	 * @throws CapabilityUnavailableException when the capability is unavailable
	 */
	@Override
	default @NotNull <T extends ProcessCapability> T capability(@NotNull Class<T> type) {
		throw new CapabilityUnavailableException(
				"Process '" + name() + "' does not expose capability " + type.getName()
		);
	}

	/**
	 * Reports whether this logical process supplies the requested capability.
	 * This describes installed capability support, not whether an operation can run during a restart.
	 * Returns false after scenario finalization. The default implementation supplies no capabilities.
	 *
	 * @param type public process capability interface
	 * @return whether the capability is installed and its owner has not been finalized
	 */
	@Override
	default boolean hasCapability(@NotNull Class<? extends ProcessCapability> type) {
		return false;
	}
}
