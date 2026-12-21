package me.whereareiam.anvil.testkit.fixtures.installer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;

/**
 * Stands in for a vendor installer. {@code --fail} prints one diagnostic line and exits with status 1. Otherwise
 * the first argument is the directory it installs into: it writes {@code server.jar} and
 * {@code libraries/library.jar} there, after appending a line to the file of {@code --record <file>} and waiting up
 * to ten seconds for the file of {@code --await <file>} to exist.
 */
public final class TestInstaller {

	public static void main(String[] args) throws Exception {
		if (args[0].equals("--fail")) {
			System.out.println("FAILED: the test installer stopped on purpose");
			System.exit(1);
		}

		Path directory = Path.of(args[0]);
		for (int index = 1; index + 1 < args.length; index += 2) {
			Path file = Path.of(args[index + 1]);
			if (args[index].equals("--record"))
				Files.writeString(file, "run\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			if (args[index].equals("--await")) await(file);
		}

		Files.createDirectories(directory.resolve("libraries"));
		Files.writeString(directory.resolve("libraries/library.jar"), "library");
		Files.writeString(directory.resolve("server.jar"), "starter");
		System.out.println("Installed into " + directory);
	}

	private static void await(Path file) throws InterruptedException {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
		while (!Files.exists(file)) {
			if (Instant.now().isAfter(deadline)) {
				System.out.println("FAILED: " + file + " did not appear");
				System.exit(2);
			}
			Thread.sleep(20);
		}
	}
}
