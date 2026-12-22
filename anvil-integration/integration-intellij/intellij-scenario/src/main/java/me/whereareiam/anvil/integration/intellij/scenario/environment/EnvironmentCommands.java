package me.whereareiam.anvil.integration.intellij.scenario.environment;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLog;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.ToolingLaunch;
import me.whereareiam.anvil.tooling.api.EnvironmentOperations;
import me.whereareiam.anvil.tooling.api.ProcessOperations;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.ToolingOperation;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionRequest;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.api.model.process.ProcessControlRequest;
import me.whereareiam.anvil.tooling.api.model.process.console.ConsoleCommandRequest;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * What can be asked of one running environment.
 * <p>
 * A command reports whether the transport accepted its request, without waiting for it to be carried out; its
 * failure is written to the environment's output. No request is accepted before the runner is ready or once the
 * environment is stopping.
 */
@RequiredArgsConstructor
public final class EnvironmentCommands {
	private final @NotNull ToolingLaunch launch;
	private final @NotNull EnvironmentExecution execution;
	private final @NotNull SessionLog log;
	private final @NotNull Runnable changed;

	/**
	 * Whether a {@link #rebuildAndRestart rebuild} is running.
	 */
	@Getter
	private volatile boolean rebuilding;

	/**
	 * Starts the remaining processes and the scenario setup.
	 *
	 * @return whether the transport accepted the request
	 */
	public @NotNull CompletableFuture<Boolean> startAll() {
		return submit(EnvironmentOperations.START_ALL, null);
	}

	/**
	 * Starts a process and its dependencies.
	 *
	 * @param process declared process name
	 * @return whether the transport accepted the request
	 */
	public @NotNull CompletableFuture<Boolean> startProcess(@NotNull String process) {
		return submit(ProcessOperations.START, control(process));
	}

	/**
	 * Stops one process while keeping the environment.
	 *
	 * @param process declared process name
	 * @return whether the transport accepted the request
	 */
	public @NotNull CompletableFuture<Boolean> stopProcess(@NotNull String process) {
		return submit(ProcessOperations.STOP, control(process));
	}

	/**
	 * Restarts one process with its retained workspace.
	 *
	 * @param process declared process name
	 * @return whether the transport accepted the request
	 */
	public @NotNull CompletableFuture<Boolean> restartProcess(@NotNull String process) {
		return submit(ProcessOperations.RESTART, control(process));
	}

	/**
	 * Rebuilds the project's artifacts, then restarts one process, which installs its assets again from the
	 * rebuilt files. Only one rebuild runs at a time.
	 *
	 * @param process declared process name
	 * @return whether the transport accepted the restart; completes exceptionally when the rebuild failed
	 */
	public @NotNull CompletableFuture<Boolean> rebuildAndRestart(@NotNull String process) {
		if (!usable()) return CompletableFuture.failedFuture(new IllegalStateException("The environment is not running."));
		if (rebuilding) return CompletableFuture.failedFuture(new IllegalStateException("The project is already being rebuilt."));

		rebuilding(true);

		return launch.rebuild()
				.whenComplete((ignored, failure) -> rebuilding(false))
				.thenCompose(ignored -> restartProcess(process));
	}

	/**
	 * Submits text to a process console.
	 *
	 * @param process declared process name
	 * @param text console command
	 * @return whether the transport accepted the request; this does not confirm execution in the game
	 */
	public @NotNull CompletableFuture<Boolean> console(@NotNull String process, @NotNull String text) {
		if (!usable()) return CompletableFuture.completedFuture(false);

		var request = ConsoleCommandRequest.builder().target(process).text(text).build();
		var exchange = launch.ready().join().request(ProcessOperations.CONSOLE, request);
		exchange.getResult().whenComplete((accepted, failure) -> {
			if (failure != null) {
				failed(failure);
				return;
			}

			if (accepted.accepted()) log.diagnostic("Command accepted by Anvil.", false);
		});

		return exchange.getSubmitted();
	}

	/**
	 * Invokes a contributed action and awaits its result.
	 *
	 * @param action selected descriptor; the runtime checks its availability again
	 * @param arguments entered values
	 * @return completed outcome, or a transport or validation failure
	 */
	public @NotNull CompletableFuture<ActionResult> invoke(
			@NotNull ActionDescriptor action,
			@NotNull Map<String, String> arguments
	) {
		if (!usable()) return CompletableFuture.failedFuture(new IllegalStateException("The environment is not running."));

		String sessionId = execution.getSnapshot().sessionId();
		if (sessionId == null) return CompletableFuture.failedFuture(new IllegalStateException("The environment is not ready."));

		var request = ActionRequest.builder()
				.sessionId(sessionId)
				.actionId(action.definition().id())
				.target(action.target())
				.arguments(arguments)
				.build();

		return launch.ready().join().request(EnvironmentOperations.INVOKE, request).getResult();
	}

	private static @NotNull ProcessControlRequest control(@NotNull String process) {
		return ProcessControlRequest.builder().target(process).build();
	}

	private <Q> @NotNull CompletableFuture<Boolean> submit(
			@NotNull ToolingOperation<Q, SessionSnapshot> operation,
			@Nullable Q request
	) {
		if (!usable()) return CompletableFuture.completedFuture(false);

		var exchange = launch.ready().join().request(operation, request);
		exchange.getResult().whenComplete((state, failure) -> {
			if (failure != null) failed(failure);
		});

		return exchange.getSubmitted();
	}

	/**
	 * Reports whether the runner's client can take a request, which then waits for nothing.
	 */
	private boolean usable() {
		return execution.isActive() && !launch.isStopping()
				&& launch.ready().isDone() && !launch.ready().isCompletedExceptionally();
	}

	private void failed(@NotNull Throwable failure) {
		// Commands pending during a stop fail with its cancellation; that is not a command failure.
		if (!launch.isStopping()) log.diagnostic("Cannot send Anvil action: " + failure.getMessage(), true);
	}

	private void rebuilding(boolean value) {
		rebuilding = value;
		changed.run();
	}
}
