package me.whereareiam.anvil.integration.intellij.scenario.tooling.process;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.account.AccountStaging;
import me.whereareiam.anvil.integration.intellij.account.StagedAccounts;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioPreparation;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLogEntry;
import me.whereareiam.anvil.integration.intellij.source.BuildIntegrations;
import me.whereareiam.anvil.integration.intellij.source.ToolingCommands;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Prepares a source and runs its tooling runtime, owning the manifest and the staged accounts they need.
 * <p>
 * Closing it waits for the processes and their output first, and then releases those files.
 */
@RequiredArgsConstructor
public final class LaunchRun implements AutoCloseable {
	private final @NotNull ScenarioSource source;
	private final @NotNull Inputs inputs;
	private final @NotNull ToolingConnection connection;
	private final @NotNull Consumer<SessionLogEntry> output;

	private volatile @Nullable Manifest manifest;
	private volatile @Nullable StagedAccounts accounts;
	private volatile @Nullable Process runner;
	private volatile int exitCode;

	/**
	 * Runs the source's preparation, which writes the manifest the runner starts from.
	 *
	 * @throws IOException if the preparation cannot start or fails
	 */
	public void prepare() throws IOException, InterruptedException {
		var preparation = inputs.prepare(source);
		manifest = new Manifest(preparation.getManifestPath());
		int result = readPreparation(connection.start(command(preparation)));
		if (result != 0 && !connection.isStopping())
			throw new IOException("Could not prepare scenarios. Open the console for build details.");
	}

	/**
	 * Runs the source's preparation again beside the runner, with a manifest of its own.
	 *
	 * @throws IOException if the preparation cannot start or fails, or the launch is stopping
	 */
	public void rebuild() throws IOException, InterruptedException {
		var preparation = inputs.prepare(source);
		try (var ignored = new Manifest(preparation.getManifestPath())) {
			int result = readPreparation(connection.startRebuild(command(preparation)));
			if (connection.isStopping()) throw new IOException("Anvil launch cancelled.");
			if (result != 0) throw new IOException("Could not rebuild the project. Open the console for build details.");
		}
	}

	/**
	 * Stages the accounts and starts the runner on the prepared manifest.
	 *
	 * @throws IOException if the accounts cannot be staged or the runner cannot start
	 */
	public void start() throws IOException {
		Manifest prepared = manifest;
		if (prepared == null) throw new IllegalStateException("The source is not prepared.");

		StagedAccounts staged = inputs.accounts();
		accounts = staged;
		List<String> command = inputs.runner(prepared.path(), staged.directory());
		runner = connection.startRunner(new ProcessBuilder(command).directory(source.getDirectory().toFile()));
	}

	/**
	 * Reads the started runner until it exits.
	 *
	 * @param messages consumer for each protocol frame
	 * @param failures reports an unexpected failure of reading its diagnostics
	 * @return the runner's exit code
	 */
	public int read(@NotNull Consumer<String> messages, @NotNull Consumer<Throwable> failures)
			throws IOException, InterruptedException {
		Process started = runner;
		if (started == null) throw new IllegalStateException("The runner is not started.");
		exitCode = connection.readRunner(started, messages, line -> diagnostic(line, true), failures);

		return exitCode;
	}

	/**
	 * Reports whether the runner process was started.
	 */
	public boolean isStarted() {
		return runner != null;
	}

	/**
	 * Returns the runner's exit code, or zero while it has not exited.
	 */
	public int exitCode() {
		return exitCode;
	}

	@Override
	public void close() throws IOException {
		// The process and readers finish first; resource closure then releases accounts and the manifest.
		try (Manifest ownedManifest = manifest; StagedAccounts ownedAccounts = accounts) {
			connection.close();
		}
	}

	private int readPreparation(Process build) throws IOException, InterruptedException {
		return connection.readPreparation(build, line -> diagnostic(line, false));
	}

	private void diagnostic(String line, boolean error) {
		output.accept(new SessionLogEntry(null, null, 0, line + "\n", error));
	}

	private static ProcessBuilder command(ScenarioPreparation preparation) {
		ProcessBuilder command = new ProcessBuilder(preparation.getCommand())
				.directory(preparation.getWorkingDirectory().toFile())
				.redirectErrorStream(true);
		command.environment().putAll(preparation.getEnvironment());

		return command;
	}

	private record Manifest(@NotNull Path path) implements AutoCloseable {
		@Override
		public void close() throws IOException {
			Files.deleteIfExists(path);
		}
	}

	/**
	 * Project services a tooling launch reads: the source's preparation, the staged accounts, and the commands
	 * that start the prepared runtime. A run receives its inputs explicitly instead of looking up services
	 * while it runs.
	 */
	@RequiredArgsConstructor
	public static final class Inputs {
		private final @NotNull BuildIntegrations integrations;
		private final @NotNull AccountStaging accounts;
		private final @NotNull ToolingCommands commands;

		/**
		 * Binds the inputs to the project's registered services.
		 */
		public static @NotNull Inputs of(@NotNull Project project) {
			return new Inputs(
					project.getService(BuildIntegrations.class),
					project.getService(AccountStaging.class),
					ApplicationManager.getApplication().getService(ToolingCommands.class));
		}

		@NotNull ScenarioPreparation prepare(@NotNull ScenarioSource source) throws IOException {
			return integrations.prepare(source);
		}

		@NotNull StagedAccounts accounts() throws IOException {
			return accounts.stage();
		}

		@NotNull List<String> runner(@NotNull Path manifest, @NotNull Path accounts) throws IOException {
			return commands.runner(manifest, accounts);
		}
	}
}
