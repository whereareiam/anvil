package me.whereareiam.anvil.environment.execution.docker.container;

import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.model.Frame;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.Closeable;
import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns streams and exit notification for one process attachment.
 */
@RequiredArgsConstructor
public final class ContainerAttachment implements AutoCloseable {
	@Getter
	private final @NotNull PipedInputStream output;
	private final @NotNull PipedOutputStream outputWriter;
	private final @NotNull PipedInputStream inputReader;
	@Getter
	private final @NotNull PipedOutputStream input;
	private final @NotNull ResultCallback.Adapter<Frame> callback;

	@Getter
	private final @NotNull CompletableFuture<Void> exited = new CompletableFuture<>();
	private final AtomicBoolean closed = new AtomicBoolean();


	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) return;
		closeQuietly(callback);
		closeQuietly(outputWriter);
		closeQuietly(inputReader);
		closeQuietly(input);
	}

	private static void closeQuietly(Closeable resource) {
		try {
			resource.close();
		} catch (IOException ignored) {
		}
	}
}
