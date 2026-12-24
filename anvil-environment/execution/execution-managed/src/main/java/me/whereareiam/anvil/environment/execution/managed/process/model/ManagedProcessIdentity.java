package me.whereareiam.anvil.environment.execution.managed.process.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.ProcessFiles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What one generation of a managed process is and how it runs, which stays the same from its start to its end: its
 * name and addresses, where its console log goes, its files and capabilities, and the lines that tell it is ready and
 * stop it.
 *
 * <pre>{@code
 * ManagedProcessIdentity.builder()
 *     .name("lobby")
 *     .address(address)
 *     .consoleDirectory(directory)
 *     .files(files)
 *     .jvm(true)
 *     .readinessPattern(Pattern.compile("Done \\("))
 *     .stopCommand("stop")
 *     .build();
 * }</pre>
 */
@Value
@Builder
public class ManagedProcessIdentity {
	/**
	 * The process's name in its scenario.
	 */
	@NotNull String name;

	/**
	 * Where clients reach the process's game listener.
	 */
	@NotNull InetSocketAddress address;

	/**
	 * Where clients reach each of the process's declared listeners, by listener name; empty when it declares none.
	 */
	@NotNull
	@Singular
	Map<String, InetSocketAddress> listeners;

	/**
	 * The directory on this machine that the process's console log is written to.
	 */
	@NotNull Path consoleDirectory;

	/**
	 * The files of the process's workspace.
	 */
	@NotNull ProcessFiles files;

	/**
	 * The owner of the process's capabilities, or null when it has none.
	 */
	@Nullable CapabilityOwner<ProcessCapability> capabilities;

	/**
	 * Whether the process is a JVM, which prints its threads on request; false for a container of any other program.
	 */
	boolean jvm;

	/**
	 * The output line that tells the process is ready, or null to wait until each of its listeners accepts
	 * connections.
	 */
	@Nullable Pattern readinessPattern;

	/**
	 * The console command that stops the process, or null to have its execution stop it.
	 */
	@Nullable String stopCommand;
}
