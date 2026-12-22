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
import java.util.concurrent.TimeUnit;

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
	 * Waits until this container exits or the bounded wait expires.
	 *
	 * @throws ProvisioningException when Docker cannot wait for it, the wait expires or is interrupted
	 */
	public void awaitExit() {
		try {
			boolean exited = DockerCalls.call("Could not wait for Docker container " + id, () -> client.waitContainerCmd(id)
					.exec(new ResultCallback.Adapter<WaitResponse>() {})
					.awaitCompletion(5, TimeUnit.MINUTES));
			if (!exited) throw new ProvisioningException("Timed out waiting for Docker container " + id);
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted waiting for Docker container " + id, failure);
		}
	}
}
