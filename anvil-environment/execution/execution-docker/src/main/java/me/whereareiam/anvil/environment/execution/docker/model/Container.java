package me.whereareiam.anvil.environment.execution.docker.model;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.exception.DockerException;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.WaitResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.environment.execution.docker.DockerCalls;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Owns one Docker container and exposes its process lifecycle to Anvil.
 */
@RequiredArgsConstructor
public final class Container {
	private final @NotNull DockerClient client;
	/**
	 * The Docker identifier for this container.
	 */
	@Getter
	private final @NotNull String id;

	/**
	 * Stops the container, escalating to SIGKILL when requested. One that has ended is left as it is.
	 */
	public void stop(boolean force) {
		if (force) {
			unlessEnded(() -> client.killContainerCmd(id).withSignal("KILL").exec());
			return;
		}

		unlessEnded(() -> client.stopContainerCmd(id).withTimeout(15).exec());
	}

	/**
	 * Removes this container forcibly.
	 */
	public void remove() {
		client.removeContainerCmd(id).withForce(true).exec();
	}

	/**
	 * Pauses this container: its processes keep their state and sockets but run nothing. One that has ended is left
	 * as it is.
	 */
	public void pause() {
		unlessEnded(() -> client.pauseContainerCmd(id).exec());
	}

	/**
	 * Resumes this paused container. One that has ended is left as it is.
	 */
	public void unpause() {
		unlessEnded(() -> client.unpauseContainerCmd(id).exec());
	}

	/**
	 * Makes a request that only a running container takes. A container can end at any moment, also between a look at
	 * it and the request, so whether Docker's refusal matters is decided by the container's state after it.
	 */
	private void unlessEnded(Runnable request) {
		try {
			request.run();
		} catch (DockerException refusal) {
			if (Boolean.TRUE.equals(client.inspectContainerCmd(id).exec().getState().getRunning())) throw refusal;
		}
	}

	/**
	 * Runs a command inside this running container and waits for it to finish.
	 *
	 * @param timeout how long to wait
	 * @param command the command and its arguments
	 * @return its exit code and output
	 */
	public @NotNull RunningContainer.CommandResult execute(@NotNull Duration timeout, @NotNull String @NotNull ... command) {
		String exec = client.execCreateCmd(id)
				.withCmd(command)
				.withAttachStdout(true)
				.withAttachStderr(true)
				.exec()
				.getId();
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		try (ResultCallback.Adapter<Frame> callback = client.execStartCmd(exec).exec(new ResultCallback.Adapter<>() {
			@Override
			public void onNext(Frame frame) {
				output.writeBytes(frame.getPayload());
			}
		})) {
			if (!callback.awaitCompletion(timeout.toMillis(), TimeUnit.MILLISECONDS))
				throw new IllegalStateException("'" + String.join(" ", command) + "' did not finish within " + timeout);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted running a command in container " + id, failure);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not close the command stream of container " + id, failure);
		}

		Long exitCode = client.inspectExecCmd(exec).exec().getExitCodeLong();

		return new RunningContainer.CommandResult(exitCode == null ? -1 : exitCode.intValue(), output.toString(StandardCharsets.UTF_8));
	}

	/**
	 * Starts this container.
	 *
	 * @throws ProvisioningException when Docker cannot start it
	 */
	public void start() {
		DockerCalls.run("Could not start Docker container " + id, () -> client.startContainerCmd(id).exec());
	}

	/**
	 * Follows this started container to its end, however long it runs.
	 *
	 * @return completes with the exit code when the container has ended, or exceptionally with a {@link ProvisioningException} when
	 *         Docker stops reporting on it
	 * @throws ProvisioningException when Docker cannot follow it
	 */
	public @NotNull CompletableFuture<Integer> onExit() {
		String attempted = "Could not wait for Docker container " + id;
		CompletableFuture<Integer> exit = new CompletableFuture<>();
		AtomicInteger exitCode = new AtomicInteger();
		DockerCalls.run(attempted, () -> client.waitContainerCmd(id).exec(new ResultCallback.Adapter<WaitResponse>() {
			@Override
			public void onNext(WaitResponse response) {
				exitCode.set(response.getStatusCode());
			}

			@Override
			public void onError(Throwable failure) {
				super.onError(failure);
				exit.completeExceptionally(new ProvisioningException(attempted, failure));
			}

			@Override
			public void onComplete() {
				super.onComplete();
				exit.complete(exitCode.get());
			}
		}));

		return exit;
	}

	/**
	 * Waits for this started container to end.
	 *
	 * @param timeout how long to wait
	 * @throws ProvisioningException when Docker cannot wait for it, or it has not ended in time
	 */
	public void awaitExit(@NotNull Duration timeout) throws InterruptedException {
		try {
			onExit().get(timeout.toMillis(), TimeUnit.MILLISECONDS);
		} catch (TimeoutException failure) {
			throw new ProvisioningException("Docker container " + id + " did not end within " + timeout, failure);
		} catch (ExecutionException failure) {
			throw new ProvisioningException("Could not wait for Docker container " + id, failure.getCause());
		}
	}
}
