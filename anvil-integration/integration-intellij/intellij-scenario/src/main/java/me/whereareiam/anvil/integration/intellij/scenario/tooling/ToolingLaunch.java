package me.whereareiam.anvil.integration.intellij.scenario.tooling;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLogEntry;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.model.ToolingOutcome;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.process.LaunchRun;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.process.ToolingConnection;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingClient;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.type.LaunchState;
import me.whereareiam.anvil.tooling.api.ScenarioOperations;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Owns one preparation and runner generation, releasing files only after process and output completion.
 * <p>
 * A launch advances through {@link LaunchState} and publishes exactly one {@link ToolingOutcome} after
 * cleanup. The first failure stops the launch and is reported to listeners immediately; later failures
 * are suppressed by it. A stop request is not a failure: it ends in {@link ToolingOutcome.Stopped}.
 */
public final class ToolingLaunch {
	private final @NotNull ScenarioSource source;
	private final @NotNull Executor executor;
	private final @NotNull LaunchProgress progress = new LaunchProgress();
	private final @NotNull LaunchListeners listeners = new LaunchListeners(this::fail);
	private final @NotNull ToolingConnection connection;
	private final @NotNull LaunchRun run;
	private final @NotNull ToolingClient client;

	public ToolingLaunch(
			@NotNull ScenarioSource source,
			@NotNull LaunchRun.Inputs inputs,
			@NotNull ToolingConnection.Starter starter
	) {
		this(source, inputs, starter, task -> ApplicationManager.getApplication().executeOnPooledThread(task));
	}

	ToolingLaunch(
			@NotNull ScenarioSource source,
			@NotNull LaunchRun.Inputs inputs,
			@NotNull ToolingConnection.Starter starter,
			@NotNull Executor executor
	) {
		this.source = source;
		this.executor = executor;
		connection = new ToolingConnection(starter, executor);
		run = new LaunchRun(source, inputs, connection, this::output);
		client = new ToolingClient(connection, executor,
				snapshot -> listeners.deliver(listener -> listener.snapshot(snapshot)), this::output, this::fail);
		client.ready().whenComplete(this::connected);
	}

	public @NotNull ScenarioSource source() {
		return source;
	}

	/**
	 * Returns the current lifecycle state.
	 */
	public @NotNull LaunchState state() {
		return progress.state();
	}

	/**
	 * Completes with the connected client, or exceptionally when the launch stops or fails first.
	 */
	public @NotNull CompletableFuture<ToolingClient> ready() {
		return progress.ready();
	}

	/**
	 * Requests the prepared runtime's scenario descriptors once and returns the shared result.
	 * <p>
	 * Discovery runs only when requested, as the first request after the handshake. A discovery failure
	 * fails the launch; stopping the launch completes the result exceptionally.
	 */
	public @NotNull CompletableFuture<List<ScenarioDescriptor>> discover() {
		if (progress.askDiscovery()) requestDiscovery();

		return progress.scenarios();
	}

	/**
	 * Completes once, after every process ended and every owned file was released.
	 */
	public @NotNull CompletableFuture<ToolingOutcome> outcome() {
		return progress.outcome();
	}

	public boolean isFinished() {
		return state() == LaunchState.FINISHED;
	}

	/**
	 * Reports whether a stop was requested or a failure began shutdown.
	 */
	public boolean isStopping() {
		return connection.isStopping();
	}

	/**
	 * Delivers events until the launch finishes or the owner is disposed, whichever comes first. The
	 * registration is released at that point, so a long-lived owner does not retain finished launches.
	 * A throwing listener fails the launch; delivery to the other listeners and resource cleanup continue.
	 */
	public void subscribe(@NotNull LaunchListener listener, @NotNull Disposable owner) {
		listeners.subscribe(listener, owner);
	}

	/**
	 * Starts preparation after the previous launch has released its processes and files.
	 */
	void startAfter(@Nullable ToolingLaunch previous) {
		progress.schedule();

		CompletableFuture<?> predecessor = previous == null ? CompletableFuture.completedFuture(null) : previous.outcome();
		try {
			predecessor.thenRunAsync(this::execute, executor).whenComplete(this::complete);
		} catch (RuntimeException schedulingFailure) {
			complete(null, schedulingFailure);
		}
	}

	/**
	 * Runs the source's preparation again while the runner keeps running, so the build rebuilds the artifacts
	 * that processes install as workspace assets. The build's output appears as diagnostics. Classes the runner
	 * has already loaded, such as the scenario definitions, are not replaced.
	 *
	 * @return completes when the build succeeded, or exceptionally when it failed or the launch stopped
	 */
	public @NotNull CompletableFuture<Void> rebuild() {
		return CompletableFuture.runAsync(() -> {
			try {
				if (state() != LaunchState.READY) throw new IOException("The environment is not running.");
				run.rebuild();
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				throw new CompletionException(interrupted);
			} catch (IOException failure) {
				throw new CompletionException(failure);
			}
		}, executor);
	}

	/**
	 * Requests shutdown. Pending requests fail with the recorded failure, or with a cancellation.
	 */
	public void stop() {
		progress.advance(LaunchState.STOPPING);
		try {
			connection.stop();
		} catch (RuntimeException | Error stoppingFailure) {
			report(stoppingFailure);
		} finally {
			closeClient("Tooling launch stopped", progress.failure());
		}
	}

	private void connected(@Nullable Void ignored, @Nullable Throwable error) {
		if (error != null) {
			progress.abandon(error);
			return;
		}

		// Discovery requested before the handshake is sent first; a request racing the handshake is sent last.
		requestDiscovery();
		progress.advance(LaunchState.READY);
		progress.connected(client);
		requestDiscovery();
	}

	private void requestDiscovery() {
		if (!progress.claimDiscovery()) return;

		client.request(ScenarioOperations.DISCOVER, null).getResult().whenComplete((definitions, error) -> {
			if (error == null) {
				progress.discovered(definitions);
				return;
			}

			progress.discoveryFailed(error);
			if (!isStopping()) fail(error);
		});
	}

	private void execute() {
		try (LaunchRun owned = run) {
			prepareAndRun(owned);
		} catch (Exception | Error cleanupFailure) {
			fail(cleanupFailure);
		}
	}

	private void prepareAndRun(@NotNull LaunchRun owned) {
		// Record execution failure before automatic cleanup adds its own failures.
		try {
			if (isStopping()) return;
			progress.advance(LaunchState.PREPARING);
			owned.prepare();
			if (isStopping()) return;

			owned.start();
			progress.advance(LaunchState.STARTING);
			readRunner(owned);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			if (!isStopping()) fail(interrupted);
		} catch (Exception | Error executionFailure) {
			if (!isStopping()) fail(executionFailure);
		}
	}

	private void readRunner(@NotNull LaunchRun owned) throws IOException, InterruptedException {
		int exitCode = owned.read(client::receive, this::fail);
		if (isStopping()) return;
		if (!progress.ready().isDone()) throw new IOException("Tooling runner exited before becoming ready.");
		if (exitCode != 0) throw new IOException("Tooling runner exited with code " + exitCode + ".");
	}

	private void complete(@Nullable Void ignored, @Nullable Throwable schedulingFailure) {
		if (!progress.claimCompletion()) return;
		if (schedulingFailure != null) fail(unwrap(schedulingFailure));

		Throwable recorded = progress.failure();
		closeClient("Tooling runner closed", recorded);

		progress.advance(LaunchState.FINISHED);
		// Release listeners before publishing, so code awaiting the outcome observes a cleaned-up launch.
		listeners.close();
		progress.finish(result(recorded));
	}

	private @NotNull ToolingOutcome result(@Nullable Throwable recorded) {
		if (recorded != null) return new ToolingOutcome.Failed(recorded);
		if (isStopping()) return new ToolingOutcome.Stopped(run.isStarted(), run.exitCode());

		return new ToolingOutcome.Finished(run.exitCode());
	}

	/**
	 * Records the first failure, stops the launch, then tells listeners.
	 */
	private void fail(@NotNull Throwable cause) {
		if (!progress.record(cause)) return;

		stop();
		listeners.deliver(listener -> listener.failed(cause));
	}

	/**
	 * Records and reports a failure raised while already stopping, without requesting another stop.
	 */
	private void report(@NotNull Throwable cause) {
		if (progress.record(cause)) listeners.deliver(listener -> listener.failed(cause));
	}

	private void closeClient(@NotNull String cancellation, @Nullable Throwable failure) {
		Throwable cause = failure == null ? new CancellationException(cancellation) : failure;
		client.close(cause);
		progress.abandon(cause);
	}

	private void output(@NotNull SessionLogEntry entry) {
		listeners.deliver(listener -> listener.output(entry));
	}

	private static @NotNull Throwable unwrap(@NotNull Throwable failure) {
		return failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
	}
}
