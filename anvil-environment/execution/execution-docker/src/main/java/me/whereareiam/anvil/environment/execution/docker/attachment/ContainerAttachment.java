package me.whereareiam.anvil.environment.execution.docker.attachment;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.StreamType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.docker.CleanupFailures;
import me.whereareiam.anvil.environment.execution.docker.DockerCalls;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import org.jetbrains.annotations.NotNull;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns the streams of one container and the notice of its exit.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContainerAttachment implements AutoCloseable {
	private static final Duration ATTACH_TIMEOUT = Duration.ofSeconds(30);
	/** How long the last output of an ended container may take to arrive after the notice of its exit. */
	private static final Duration DRAIN_TIMEOUT = Duration.ofSeconds(5);

	private final @NotNull ContainerOutput output;
	/**
	 * Receives what the container writes to its standard error: {@link #output} itself for a console.
	 */
	private final @NotNull ContainerOutput error;
	private final ContainerInput input = new ContainerInput();
	private final ResultCallback.Adapter<Frame> frames = new ResultCallback.Adapter<>() {
		@Override
		public void onNext(Frame frame) {
			(frame.getStreamType() == StreamType.STDERR ? error : output).write(frame.getPayload());
		}
	};

	/**
	 * Completes with the container's exit code when it ends, or exceptionally when Docker stops reporting on it.
	 */
	@Getter
	private final @NotNull CompletableFuture<Integer> exited = new CompletableFuture<>();
	private final AtomicBoolean closed = new AtomicBoolean();

	/**
	 * Attaches to a created container as its console, whose output and error output are one stream, and starts it.
	 *
	 * @param client the Docker client
	 * @param container the created container
	 * @return the attachment, whose streams are closed again when this fails
	 * @throws ProvisioningException when Docker cannot attach to or start the container, or the wait is interrupted
	 */
	public static @NotNull ContainerAttachment console(@NotNull DockerClient client, @NotNull Container container) {
		ContainerOutput console = new ContainerOutput();

		return new ContainerAttachment(console, console).open(client, container);
	}

	/**
	 * Attaches to a created container with its error output as a stream of its own, and starts it.
	 *
	 * @param client the Docker client
	 * @param container the created container
	 * @return the attachment, whose streams are closed again when this fails
	 * @throws ProvisioningException when Docker cannot attach to or start the container, or the wait is interrupted
	 */
	public static @NotNull ContainerAttachment streams(@NotNull DockerClient client, @NotNull Container container) {
		return new ContainerAttachment(new ContainerOutput(), new ContainerOutput()).open(client, container);
	}

	private ContainerAttachment open(DockerClient client, Container container) {
		try {
			CleanupFailures.undoing(this::close, () -> connect(client, container));
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted while attaching to a Docker container", failure);
		}

		return this;
	}

	private void connect(DockerClient client, Container container) throws InterruptedException {
		// The attach is asynchronous. A container that prints its ready line at once, such as Redis, would print
		// it before the stream is connected, and the line would be lost. So the stream also replays what the
		// container printed since it started, and the container starts only once the stream is connected.
		DockerCalls.run("Could not attach Docker container " + container.id(), () -> client.attachContainerCmd(container.id())
				.withStdOut(true)
				.withStdErr(true)
				.withStdIn(input)
				.withLogs(true)
				.withFollowStream(true)
				.exec(frames));
		if (!frames.awaitStarted(ATTACH_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS))
			throw new ProvisioningException("Docker did not connect to the output of container " + container.id()
					+ " within " + ATTACH_TIMEOUT);

		container.start();
		container.onExit().whenComplete((exitCode, failure) -> {
			if (failure == null) exited.complete(exitCode);
			else exited.completeExceptionally(failure);
			drain();
			close();
		});
	}

	/**
	 * Waits for the last output of the ended container, which can explain why it ended.
	 */
	private void drain() {
		try {
			frames.awaitCompletion(DRAIN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * Returns what the container prints.
	 *
	 * @return its output, with its error output when this is a console
	 */
	public @NotNull InputStream output() {
		return output.reader();
	}

	/**
	 * Returns what the container writes to its standard error.
	 *
	 * @return its error output, which for a console is {@link #output()}
	 */
	public @NotNull InputStream error() {
		return error.reader();
	}

	/**
	 * Returns the container's standard input.
	 *
	 * @return a stream any thread may write to
	 */
	public @NotNull OutputStream input() {
		return input.writer();
	}

	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) return;
		closeQuietly(frames);
		closeQuietly(output);
		closeQuietly(error);
		closeQuietly(input);
	}

	private static void closeQuietly(Closeable resource) {
		try {
			resource.close();
		} catch (IOException ignored) {
		}
	}
}
