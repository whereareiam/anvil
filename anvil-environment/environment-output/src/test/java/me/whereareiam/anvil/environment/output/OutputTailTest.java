package me.whereareiam.anvil.environment.output;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class OutputTailTest {
	@TempDir
	Path temporary;

	@Test
	void carriesTheLastLinesOfTheOutput() throws IOException {
		Path output = Files.writeString(temporary.resolve("install.log"), lines(1, 50));

		IllegalStateException failure = OutputTail.failure("Installer failed with exit code 1", output, IllegalStateException::new);

		assertEquals("Installer failed with exit code 1; last 40 of 50 lines of " + output + ":\n" + lines(11, 50),
				failure.getMessage());
	}

	@Test
	void carriesAllOfAShortOutput() throws IOException {
		Path output = Files.writeString(temporary.resolve("install.log"), "Error: could not reach the server\n");

		IllegalStateException failure = OutputTail.failure("Installer failed", output, IllegalStateException::new);

		assertEquals("Installer failed; last 1 of 1 lines of " + output + ":\nError: could not reach the server",
				failure.getMessage());
	}

	@Test
	void saysWhenTheProcessWroteNothing() throws IOException {
		Path output = Files.createFile(temporary.resolve("install.log"));

		IllegalStateException failure = OutputTail.failure("Installer failed", output, IllegalStateException::new);

		assertEquals("Installer failed; it wrote no output to " + output, failure.getMessage());
	}

	@Test
	void attachesTheReasonTheOutputCouldNotBeRead() {
		Path output = temporary.resolve("missing.log");

		IllegalStateException failure = OutputTail.failure("Installer failed", output, IllegalStateException::new);

		assertEquals("Installer failed; its output " + output + " could not be read", failure.getMessage());
		assertInstanceOf(NoSuchFileException.class, failure.getSuppressed()[0]);
	}

	private static String lines(int first, int last) {
		return IntStream.rangeClosed(first, last).mapToObj(line -> "line " + line).collect(Collectors.joining("\n"));
	}
}
