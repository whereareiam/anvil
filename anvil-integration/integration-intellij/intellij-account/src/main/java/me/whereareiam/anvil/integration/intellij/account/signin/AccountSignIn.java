package me.whereareiam.anvil.integration.intellij.account.signin;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import me.whereareiam.anvil.integration.intellij.account.AccountLibrary;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioPreparation;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.source.BuildIntegrations;
import me.whereareiam.anvil.integration.intellij.source.ToolingCommands;
import org.jetbrains.annotations.NotNull;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * One browser sign-in that saves an account into a directory, including its child processes and manifest.
 * <p>
 * Signing in runs the source's preparation, then the prepared runtime's authentication entry point, which
 * prints the sign-in link and writes the account file. Disposing the operation cancels it and terminates
 * whichever process is running.
 */
public final class AccountSignIn implements Disposable {
	private final @NotNull Callable<ScenarioPreparation> planner;
	private final @NotNull ToolingCommands commands;
	private final @NotNull AccountDestination destination;
	private final @NotNull Consumer<String> output;
	private final @NotNull SignInProcesses processes;
	private final @NotNull CompletableFuture<Void> completion = new CompletableFuture<>();

	private boolean started;

	AccountSignIn(
			@NotNull Callable<ScenarioPreparation> planner,
			@NotNull ToolingCommands commands,
			@NotNull AccountDestination destination,
			@NotNull Consumer<String> output,
			@NotNull SignInProcesses.ProcessLauncher launcher
	) {
		this.planner = planner;
		this.commands = commands;
		this.destination = destination;
		this.output = output;

		processes = new SignInProcesses(output, launcher);
	}

	/**
	 * Creates a sign-in that saves the account into the project's account directory.
	 *
	 * @param source scenario source whose prepared runtime performs the sign-in
	 * @param output receives progress and the authentication process's output, line by line, on any thread
	 */
	public static @NotNull AccountSignIn forProject(
			@NotNull Project project,
			@NotNull ScenarioSource source,
			@NotNull String accountId,
			@NotNull Consumer<String> output
	) {
		return new AccountSignIn(
				() -> project.getService(BuildIntegrations.class).prepare(source),
				ApplicationManager.getApplication().getService(ToolingCommands.class),
				new AccountDestination(AccountLibrary.getInstance(project).directory(), accountId),
				output,
				ProcessBuilder::start
		);
	}

	/**
	 * Starts this operation once on the supplied executor. Repeated calls return the original
	 * completion future and do not launch another preparation or authentication process.
	 *
	 * @param executor executor used for blocking preparation and child-process I/O
	 * @return completion after authentication and cleanup, or an exceptional cancellation or failure
	 */
	public @NotNull CompletableFuture<Void> start(@NotNull Executor executor) {
		synchronized (this) {
			if (started || processes.isCancelled()) return completion;

			started = true;
		}

		try {
			executor.execute(this::complete);
		} catch (RuntimeException failure) {
			completion.completeExceptionally(failure);
		}

		return completion;
	}

	private void complete() {
		try {
			signIn();
			completion.complete(null);
		} catch (Exception failure) {
			if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
			completion.completeExceptionally(failure);
		}
	}

	private void signIn() throws Exception {
		processes.checkCancelled();
		output.accept("Preparing account sign-in…");

		ScenarioPreparation preparation = planner.call();
		if (preparation == null) throw new IOException("The preparation planner returned no plan.");

		Path manifest = preparation.getManifestPath();
		try (Closeable ignored = () -> Files.deleteIfExists(manifest)) {
			prepare(preparation);
			output.accept("Follow the sign-in instructions below. " +
					"The account will be saved to this project's account directory.");
			authenticate(preparation);
		}
	}

	private void prepare(@NotNull ScenarioPreparation preparation) throws IOException, InterruptedException {
		var command = new ProcessBuilder(preparation.getCommand()).directory(preparation.getWorkingDirectory().toFile());
		command.environment().putAll(preparation.getEnvironment());
		processes.run(command, "Could not prepare account sign-in");
	}

	private void authenticate(@NotNull ScenarioPreparation preparation) throws IOException, InterruptedException {
		var command = commands.authentication(
				preparation.getManifestPath(), destination.getDirectory(), destination.getAccountId());
		processes.run(new ProcessBuilder(command).directory(preparation.getWorkingDirectory().toFile()), "Sign-in failed");
	}

	@Override
	public void dispose() {
		processes.cancel();
		synchronized (this) {
			if (started) return;
		}

		completion.completeExceptionally(new CancellationException("Sign-in cancelled."));
	}
}
