package me.whereareiam.anvil.workbench.local;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.provisioning.artifact.api.ArtifactResolver;
import me.whereareiam.anvil.environment.provisioning.java.api.JavaProvisioner;
import me.whereareiam.anvil.environment.provisioning.workspace.api.WorkspaceProvisioner;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.api.model.JavaMainLaunch;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import me.whereareiam.anvil.workbench.requirement.MachineCapacity;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The workbench of the machine the engine runs on, assembled in the engine's own JVM from the environment's
 * blocks: the filesystem cache, artifact, Java and workspace provisioning below the engine's cache directory,
 * and the execution providers the runner installed or supplied.
 *
 * <p>Its processes may contact every host, and its capacity is the machine's. When it serves engines of other
 * machines, each uses it {@link #under(DownloadPolicy) under} a download policy of its own.</p>
 */
public final class LocalWorkbench implements Workbench {
	/**
	 * Name of the workbench in the engine's own JVM.
	 */
	public static final String NAME = "local";
	private static final String ANY_HOST = "*";

	private final @NotNull MachineServices machine;
	private final @NotNull EngineServices services;
	private final boolean ownsMachine;
	private boolean closed;

	/**
	 * Opens the machine's services below the engine's cache directory, under the download policy the engine's options
	 * declare. Failed construction releases every acquired service.
	 *
	 * @param options resolved engine options
	 * @param executions execution providers by identifier, installed and supplied by the runner
	 * @throws IllegalArgumentException when the options are both offline and refreshing
	 */
	public LocalWorkbench(@NotNull EngineOptions options, @NotNull Map<String, ExecutionProvider> executions) {
		DownloadPolicy policy = DownloadPolicy.of(options);
		machine = new MachineServices(options, executions);
		services = CleanupFailures.undoing(machine::close, () -> new EngineServices(machine, policy));
		ownsMachine = true;
	}

	private LocalWorkbench(@NotNull MachineServices machine, @NotNull DownloadPolicy policy) {
		this.machine = machine;
		services = new EngineServices(machine, policy);
		ownsMachine = false;
	}

	/**
	 * Opens this workbench as another engine uses it, under that engine's download policy. Both keep their files in one
	 * cache and share the ports, the execution providers and the limit on simultaneous downloads. The view borrows them
	 * all: it is usable while this workbench is open, and closing it releases nothing.
	 *
	 * @param policy what the workbench may download for that engine
	 * @return this workbench under that policy
	 */
	public @NotNull Workbench under(@NotNull DownloadPolicy policy) {
		return new LocalWorkbench(machine, policy);
	}

	@Override
	public @NotNull String name() {
		return NAME;
	}

	@Override
	public @NotNull WorkbenchFacts facts() {
		var facts = WorkbenchFacts.builder()
				.workbenchName(NAME)
				.local(true)
				.processors(MachineCapacity.processors())
				.memoryMegabytes(MachineCapacity.memoryMegabytes())
				.executions(executions().keySet())
				.reachableHost(ANY_HOST);
		executions().forEach((id, provider) -> {
			String reason = provider.unavailableReason();
			if (reason != null) facts.unavailableExecution(id, reason);
		});

		return facts.build();
	}

	@Override
	public @NotNull Map<String, BoundExecutionProvider> executions() {
		return services.executions();
	}

	@Override
	public @NotNull Path workDirectory() {
		return machine.workDirectory();
	}

	@Override
	public @NotNull Path cacheDirectory() {
		return machine.cacheDirectory();
	}

	/**
	 * The engine's machine is this workbench's, so a file stays where it is.
	 */
	@Override
	public @NotNull Path store(@NotNull Path file) {
		return file.toAbsolutePath().normalize();
	}

	/**
	 * The engine's loopback is this workbench's, so the service is reachable already.
	 */
	@Override
	public void expose(int port) {
	}

	/**
	 * Starts the JVM with the engine's own Java runtime, which must be recent enough.
	 * The Java launcher reads the class path from a file so the operating system's command line limit
	 * does not restrict how many libraries the worker can load.
	 */
	@Override
	public @NotNull Process launch(@NotNull JavaMainLaunch launch) throws IOException {
		int java = Runtime.version().feature();
		if (java < launch.javaVersion())
			throw new IllegalStateException(launch.mainClass() + " requires Java " + launch.javaVersion()
					+ ", but the local workbench runs Java " + java);

		String executable = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
		List<String> command = new ArrayList<>();
		command.add(Path.of(System.getProperty("java.home"), "bin", executable).toString());
		command.addAll(launch.jvmArguments());

		try (var classpath = new JavaClasspathFile(workDirectory())) {
			command.add(classpath.write(launch.classpath()));
			command.add(launch.mainClass());
			command.addAll(launch.arguments());

			Process process = new ProcessBuilder(command).start();
			classpath.keepUntilExit(process);

			return process;
		}
	}

	@Override
	public @NotNull ArtifactResolver artifacts() {
		return services.artifacts();
	}

	@Override
	public @NotNull JavaProvisioner java() {
		return services.java();
	}

	@Override
	public @NotNull WorkspaceProvisioner workspaces() {
		return machine.workspaces();
	}

	/**
	 * Closes the download transport, unless this is a view, which only borrows it. Repeated calls have no effect.
	 */
	@Override
	public synchronized void close() {
		if (closed || !ownsMachine) return;

		closed = true;
		machine.close();
	}
}
