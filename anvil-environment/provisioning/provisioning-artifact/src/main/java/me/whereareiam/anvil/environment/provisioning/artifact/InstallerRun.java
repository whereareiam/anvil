package me.whereareiam.anvil.environment.provisioning.artifact;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.output.OutputTail;
import me.whereareiam.anvil.environment.provisioning.artifact.api.ArtifactInstallerCommand;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * One run of a vendor installer into a staging directory, on the Java of this JVM. Its output goes to a log file,
 * and a run that fails, times out or writes no product throws a failure carrying the end of that output through
 * {@link OutputTail}.
 */
@RequiredArgsConstructor
final class InstallerRun {
	private static final long TIMEOUT_MINUTES = 15;

	private final @NotNull ArtifactInstallerCommand command;
	private final @NotNull Path log;

	/**
	 * Runs the installer into the staging directory and returns once it has written its product.
	 *
	 * @param staging empty directory the installer writes into
	 * @throws IOException when the installer cannot be started
	 */
	void into(@NotNull Path staging) throws IOException {
		Process process = new ProcessBuilder(commandLine(staging))
				.directory(staging.toFile())
				.redirectErrorStream(true)
				.redirectOutput(log.toFile())
				.start();

		try {
			if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
				process.destroyForcibly();
				throw failure("did not finish within " + TIMEOUT_MINUTES + " minutes");
			}
		} catch (InterruptedException interrupted) {
			process.destroyForcibly();
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted while running the " + command.name(), interrupted);
		}

		if (process.exitValue() != 0) throw failure("failed with exit code " + process.exitValue());
		if (!Files.isRegularFile(staging.resolve(command.product()))) throw failure("produced no " + command.product());
	}

	private List<String> commandLine(Path staging) {
		List<String> line = new ArrayList<>();
		line.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
		line.add("-jar");
		line.add(command.installer().toString());
		for (String argument : command.arguments())
			line.add(argument.equals(ArtifactInstallerCommand.STAGING) ? staging.toString() : argument);

		return line;
	}

	private ProvisioningException failure(String outcome) {
		return OutputTail.failure(command.name() + " " + outcome, log, ProvisioningException::new);
	}
}
