package me.whereareiam.anvil.environment.execution.managed.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.managed.process.console.ManagedProcessConsole;
import me.whereareiam.anvil.environment.execution.managed.process.model.ManagedProcessIdentity;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Takes the dumps of one process generation through its JVM's diagnostic commands: one a test
 * asks for goes to a file in the workspace, the threads of a process that hangs to its console log.
 */
@RequiredArgsConstructor
final class ProcessDumps {
	private static final Duration THREADS_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration HEAP_TIMEOUT = Duration.ofMinutes(5);
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss.SSS");

	private final @NotNull ManagedProcessIdentity identity;
	private final @NotNull ManagedProcessConsole console;

	/**
	 * Takes a dump a test asked for.
	 *
	 * @param execution the running process
	 * @param kind      what to dump
	 * @return the path of the written file below the workspace
	 */
	@NotNull String take(@NotNull ProcessExecution execution, @NotNull DumpKind kind) {
		String time = LocalDateTime.now().format(FILE_TIME);
		String file = switch (kind) {
			case THREADS -> threads(execution, "threads-" + time + ".txt");
			case HEAP -> heap(execution, "heap-" + time + ".hprof");
		};
		console.record("[Anvil] A dump of process '" + identity.name() + "' was written to " + file);

		return file;
	}

	/**
	 * Records what the threads of a process that hangs wait for in its console log, before it is ended. A process that
	 * is no JVM has none.
	 *
	 * @param execution the hanging process
	 * @param missed    what it did not do, such as {@code did not become ready in time}
	 */
	void ofHanging(@NotNull ProcessExecution execution, @NotNull String missed) {
		if (!identity.jvm()) return;

		String threads = threads(execution);
		console.record("[Anvil] Process '" + identity.name() + "' " + missed + "; its threads:");
		threads.lines().forEach(console::record);
	}

	private String threads(ProcessExecution execution) {
		return run(execution, THREADS_TIMEOUT, "Thread.print", "-l");
	}

	private String threads(ProcessExecution execution, String file) {
		try {
			identity.files().write(file, threads(execution));
		} catch (IOException failure) {
			throw new ProcessException(identity.name(), "Could not write the threads of process '" + identity.name() + "'", failure);
		}

		return file;
	}

	private String heap(ProcessExecution execution, String file) {
		// The JVM resolves the name against its working directory, the workspace, wherever that is.
		String answer = run(execution, HEAP_TIMEOUT, "GC.heap_dump", file);
		// The JVM reports a full disk in its answer only.
		if (!answer.contains("Heap dump file created")) throw refused("GC.heap_dump", answer);

		return file;
	}

	private String run(ProcessExecution execution, Duration timeout, String... command) {
		RunningContainer.CommandResult result = execution.diagnose(timeout, command);
		if (result.exitCode() != 0) throw refused(command[0], result.output());

		return result.output();
	}

	private ProcessException refused(String command, String answer) {
		String name = identity.name();
		return new ProcessException(name, "Process '" + name + "' did not carry out " + command + ": " + answer.strip());
	}
}
