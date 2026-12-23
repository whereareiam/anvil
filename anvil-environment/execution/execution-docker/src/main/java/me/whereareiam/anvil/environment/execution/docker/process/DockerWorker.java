package me.whereareiam.anvil.environment.execution.docker.process;

import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.docker.CleanupFailures;
import me.whereareiam.anvil.environment.execution.docker.DockerContainerFactory;
import me.whereareiam.anvil.environment.execution.docker.attachment.ContainerAttachment;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import me.whereareiam.anvil.environment.execution.docker.model.ContainerPlacement;
import me.whereareiam.anvil.environment.execution.docker.model.WorkerContainerConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * A JVM in a container of its own on the scenario's network, beside the containers of the processes it joins. It sees
 * nothing of the host but its class path, which it cannot change.
 */
public final class DockerWorker extends Process implements AutoCloseable {
	/** What a JVM Docker lost track of reports, as a killed one does. */
	private static final int UNKNOWN_EXIT = 137;
	private static final String CLASSPATH = "/anvil/classpath/";

	private final Container container;
	private final ContainerAttachment attachment;
	private boolean closed;

	/**
	 * Creates and starts the container.
	 *
	 * @param docker creates and attaches containers
	 * @param image identifier of an image that ships a recent enough Java
	 * @param placement the scenario's network, and the container's alias on it
	 * @param launch class path, main class and arguments
	 */
	public DockerWorker(
			@NotNull DockerContainerFactory docker,
			@NotNull String image,
			@NotNull ContainerPlacement placement,
			@NotNull JavaMainLaunch launch
	) {
		var configuration = WorkerContainerConfiguration.builder()
				.name("anvil-worker-" + UUID.randomUUID())
				.placement(placement)
				.image(image)
				.command(launch.jvmArguments());

		List<String> classpath = new ArrayList<>();
		for (Path entry : launch.classpath()) {
			if (!Files.exists(entry)) continue;

			// Numbered, because entries of different directories can share a name.
			String mounted = CLASSPATH + classpath.size() + "/" + entry.getFileName();
			configuration.mount(mounted, entry.toAbsolutePath());
			classpath.add(mounted);
		}
		configuration.argument("-cp").argument(String.join(":", classpath)).argument(launch.mainClass()).command(launch.arguments());

		container = docker.createWorker(configuration.build());
		attachment = CleanupFailures.undoing(container::remove, () -> docker.attachStreams(container));
	}

	@Override
	public OutputStream getOutputStream() {
		return attachment.input();
	}

	@Override
	public InputStream getInputStream() {
		return attachment.output();
	}

	@Override
	public InputStream getErrorStream() {
		return attachment.error();
	}

	@Override
	public boolean isAlive() {
		return !attachment.exited().isDone();
	}

	@Override
	public CompletableFuture<Process> onExit() {
		return attachment.exited().handle((exitCode, failure) -> this);
	}

	@Override
	public int waitFor() throws InterruptedException {
		try {
			return attachment.exited().get();
		} catch (ExecutionException lost) {
			return UNKNOWN_EXIT;
		}
	}

	@Override
	public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
		try {
			attachment.exited().get(timeout, unit);
			return true;
		} catch (TimeoutException running) {
			return false;
		} catch (ExecutionException lost) {
			return true;
		}
	}

	@Override
	public int exitValue() {
		if (isAlive()) throw new IllegalThreadStateException("The container is still running");

		return attachment.exited().isCompletedExceptionally() ? UNKNOWN_EXIT : attachment.exited().join();
	}

	@Override
	public void destroy() {
		if (isAlive()) container.stop(false);
	}

	@Override
	public Process destroyForcibly() {
		if (isAlive()) container.stop(true);

		return this;
	}

	/**
	 * Removes the container, ending the JVM when it still runs.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;

		closed = true;
		container.remove();
	}
}
