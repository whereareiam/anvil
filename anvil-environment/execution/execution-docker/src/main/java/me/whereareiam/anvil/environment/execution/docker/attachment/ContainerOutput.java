package me.whereareiam.anvil.environment.execution.docker.attachment;

import lombok.Getter;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;

import java.io.Closeable;
import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;

/**
 * One output stream of a container, which the attachment writes and the container's owner reads.
 */
final class ContainerOutput implements Closeable {
	private static final int BUFFER = 64 * 1024;

	@Getter
	private final @NotNull PipedInputStream reader = new PipedInputStream(BUFFER);
	private final @NotNull PipedOutputStream writer;

	ContainerOutput() {
		try {
			writer = new PipedOutputStream(reader);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not create a Docker container stream", failure);
		}
	}

	void write(byte @NotNull [] bytes) {
		try {
			writer.write(bytes);
			writer.flush();
		} catch (IOException failure) {
			throw new ProvisioningException("Could not forward Docker output", failure);
		}
	}

	/**
	 * Ends the output after what was written so far, which stays readable.
	 */
	@Override
	public void close() throws IOException {
		writer.close();
	}
}
