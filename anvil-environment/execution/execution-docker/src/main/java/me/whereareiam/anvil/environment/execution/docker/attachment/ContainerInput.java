package me.whereareiam.anvil.environment.execution.docker.attachment;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * What is written to a container's standard input, read by the attachment that forwards it.
 *
 * <p>Any thread may write and then end, which {@link java.io.PipedInputStream} takes for a broken pipe: a player's
 * requests come from whichever thread a test runs on.</p>
 */
final class ContainerInput extends InputStream {
	private static final byte[] END = new byte[0];

	private final BlockingQueue<byte[]> written = new LinkedBlockingQueue<>();
	private byte[] current = END;
	private int position;
	private boolean ended;
	private volatile boolean closed;

	/**
	 * Returns the stream whose bytes this one delivers; closing it ends the input.
	 */
	@NotNull OutputStream writer() {
		return new OutputStream() {
			@Override
			public void write(int value) throws IOException {
				write(new byte[]{(byte) value}, 0, 1);
			}

			@Override
			public void write(byte @NotNull [] bytes, int offset, int length) throws IOException {
				if (closed) throw new IOException("The container's input is closed");
				if (length > 0) written.add(Arrays.copyOfRange(bytes, offset, offset + length));
			}

			@Override
			public void close() {
				ContainerInput.this.close();
			}
		};
	}

	@Override
	public int read() throws IOException {
		byte[] single = new byte[1];

		return read(single, 0, 1) < 0 ? -1 : single[0] & 0xFF;
	}

	@Override
	public int read(byte @NotNull [] target, int offset, int length) throws IOException {
		if (length == 0) return 0;
		if (position == current.length && !next()) return -1;

		int count = Math.min(length, current.length - position);
		System.arraycopy(current, position, target, offset, count);
		position += count;

		return count;
	}

	/**
	 * Waits for the next written bytes and returns whether there are any before the end.
	 */
	private boolean next() throws IOException {
		if (ended) return false;

		try {
			current = written.take();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted reading the container's input", interrupted);
		}
		position = 0;
		ended = current == END;

		return !ended;
	}

	/**
	 * Ends the input after what was written so far.
	 */
	@Override
	public void close() {
		if (closed) return;

		closed = true;
		written.add(END);
	}
}
