package me.whereareiam.anvil.workbench.server.connection;

import java.io.IOException;
import java.io.InputStream;

/**
 * Ends an upload after the size its header announced, as the engine keeps the connection open for the answer.
 */
final class BoundedInput extends InputStream {
	private final InputStream input;
	private long remaining;

	BoundedInput(InputStream input, long size) {
		this.input = input;
		this.remaining = size;
	}

	@Override
	public int read() throws IOException {
		if (remaining <= 0) return -1;
		int value = input.read();
		if (value >= 0) remaining--;

		return value;
	}

	@Override
	public int read(byte[] buffer, int offset, int length) throws IOException {
		if (remaining <= 0) return -1;
		int read = input.read(buffer, offset, (int) Math.min(length, remaining));
		if (read > 0) remaining -= read;

		return read;
	}
}
