package me.whereareiam.anvil.environment.execution.local.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Starts JVMs that join a scenario's processes on the host, with the Java runtime that runs Anvil.
 *
 * <p>The Java launcher reads the class path from a file, so the operating system's command line limit does not
 * restrict how many libraries the JVM can load.</p>
 */
@RequiredArgsConstructor
public final class JavaMainLauncher {
	/**
	 * Where a running JVM's class path file lies.
	 */
	private final @NotNull Path directory;

	/**
	 * Starts a JVM.
	 *
	 * @param launch class path, main class, arguments and minimum Java version
	 * @return the started JVM
	 * @throws IOException when it cannot be started
	 * @throws IllegalStateException when this JVM's Java is older than the launch needs
	 */
	public @NotNull Process start(@NotNull JavaMainLaunch launch) throws IOException {
		int java = Runtime.version().feature();
		if (java < launch.javaVersion())
			throw new IllegalStateException(launch.mainClass() + " requires Java " + launch.javaVersion()
					+ ", but local execution runs it on Java " + java);

		String executable = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
		List<String> command = new ArrayList<>();
		command.add(Path.of(System.getProperty("java.home"), "bin", executable).toString());
		command.addAll(launch.jvmArguments());

		try (var classpath = new JavaClasspathFile(directory)) {
			command.add(classpath.write(launch.classpath()));
			command.add(launch.mainClass());
			command.addAll(launch.arguments());

			Process process = new ProcessBuilder(command).start();
			classpath.keepUntilExit(process);

			return process;
		}
	}
}
