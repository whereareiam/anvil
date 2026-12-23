package me.whereareiam.anvil.environment.execution.local.process;

import org.jetbrains.annotations.NotNull;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * One Java launcher's argument file. The launching thread owns it until a process has started.
 */
final class JavaClasspathFile implements Closeable {
	private final Path file;
	private boolean retained;

	JavaClasspathFile(@NotNull Path directory) throws IOException {
		file = Files.createTempFile(Files.createDirectories(directory), "classpath-", ".args");
	}

	/**
	 * Writes the class path in the native launcher's encoding and returns its command line argument.
	 */
	@NotNull String write(@NotNull List<Path> entries) throws IOException {
		Files.writeString(file, argument(entries), Charset.forName(System.getProperty("native.encoding")));
		return "@" + file.toAbsolutePath();
	}

	/**
	 * The child may still need to open the file after ProcessBuilder.start() returns.
	 */
	void keepUntilExit(@NotNull Process process) {
		process.onExit().thenRun(this::deleteAfterExit);
		retained = true;
	}

	@Override
	public void close() throws IOException {
		if (!retained) Files.deleteIfExists(file);
	}

	private void deleteAfterExit() {
		try {
			Files.deleteIfExists(file);
		} catch (IOException failure) {
			System.getLogger(JavaClasspathFile.class.getName()).log(System.Logger.Level.WARNING, "Could not delete " + file, failure);
		}
	}

	/**
	 * Quote only the characters the Java launcher would parse as separators, comments or quotes.
	 * Outside quotes it reads Windows backslashes literally, including those in multibyte path encodings.
	 */
	private static String argument(List<Path> entries) {
		String classpath = String.join(File.pathSeparator, entries.stream().map(Path::toString).toList());
		if (classpath.isEmpty()) return "-cp\n\"\"\n";

		StringBuilder argument = new StringBuilder("-cp\n");
		for (int index = 0; index < classpath.length(); index++) {
			char character = classpath.charAt(index);
			switch (character) {
				case ' ', '\t', '\f', '#', '\'' -> argument.append('"').append(character).append('"');
				case '"' -> argument.append("'\"'");
				case '\r' -> argument.append("\"\\r\"");
				case '\n' -> argument.append("\"\\n\"");
				default -> argument.append(character);
			}
		}

		return argument.append('\n').toString();
	}
}
