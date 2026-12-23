package me.whereareiam.anvil.platform.api.distribution.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Sha256Test {
	private static final String FIXTURE = "f16d05ec6b29248d2c61adb1e9263f78e4f7bace1b955014a2d17872cfe4064d";

	@TempDir
	Path directory;

	@Test
	void namesTheSameContentWhateverTheCaseOfItsDigits() {
		Sha256 lower = Sha256.parse(FIXTURE);
		Sha256 upper = Sha256.parse(FIXTURE.toUpperCase());

		assertEquals(lower, upper);
		assertEquals(lower.hashCode(), upper.hashCode());
		assertEquals(FIXTURE, upper.toString());
		assertNotEquals(Sha256.parse("ab".repeat(32)), lower);
	}

	@ParameterizedTest
	@MethodSource("malformed")
	void refusesTextThatIsNoSha256(String text) {
		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> Sha256.parse(text));

		assertEquals("a SHA-256 has 64 hexadecimal digits: " + text, refused.getMessage());
	}

	private static Stream<String> malformed() {
		return Stream.of("", "abc", FIXTURE.substring(1), FIXTURE + "0", "g" + FIXTURE.substring(1), FIXTURE + "\n",
				"sha256:" + FIXTURE);
	}

	@Test
	void computesTheSha256OfAFile() throws IOException {
		Path file = Files.writeString(directory.resolve("server.jar"), "fixture");

		assertEquals(Sha256.parse(FIXTURE), Sha256.of(file));
	}

	@Test
	void reportsAFileThatDoesNotExist() {
		assertThrows(NoSuchFileException.class, () -> Sha256.of(directory.resolve("missing.jar")));
	}
}
