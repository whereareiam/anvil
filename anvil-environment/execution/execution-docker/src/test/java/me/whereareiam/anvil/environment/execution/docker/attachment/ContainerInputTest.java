package me.whereareiam.anvil.environment.execution.docker.attachment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Timeout(10)
class ContainerInputTest {
	private final ContainerInput input = new ContainerInput();
	private final OutputStream writer = input.writer();

	@Test
	void deliversWhatThreadsWroteThatHaveEndedSince() throws Exception {
		for (String line : new String[]{"first\n", "second\n"}) {
			Thread thread = Thread.ofPlatform().start(() -> write(line));
			thread.join();
			assertEquals(line, new String(input.readNBytes(line.length()), StandardCharsets.UTF_8));
		}
	}

	@Test
	void endsAfterWhatWasWrittenBeforeItClosed() throws Exception {
		write("last");
		writer.close();
		writer.close();

		assertEquals("last", new String(input.readAllBytes(), StandardCharsets.UTF_8));
		assertEquals(-1, input.read());
		assertThrows(IOException.class, () -> writer.write(1));
	}

	private void write(String text) {
		try {
			writer.write(text.getBytes(StandardCharsets.UTF_8));
		} catch (IOException failure) {
			throw new AssertionError(failure);
		}
	}
}
