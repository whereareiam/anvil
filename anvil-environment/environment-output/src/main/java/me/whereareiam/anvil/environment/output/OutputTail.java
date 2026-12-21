package me.whereareiam.anvil.environment.output;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/**
 * Builds the failure of a process that wrote its output to a file, carrying the last {@value #LINES} lines of that
 * output: the one way every part of Anvil that runs a process to completion, such as a vendor installer or a Java
 * inspection, reports why it failed. The output is in the message itself, so the reason reaches a build log even
 * when the file is deleted or discarded with the machine's cache.
 *
 * <pre>{@code
 * if (process.exitValue() != 0)
 *     throw OutputTail.failure("NeoForge installer failed with exit code 1", log, ProvisioningException::new);
 * // NeoForge installer failed with exit code 1; last 2 of 2 lines of /cache/server-install.log:
 * // Downloading libraries
 * // Error: could not reach maven.neoforged.net
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OutputTail {
	/**
	 * How many lines from the end of the output a failure carries.
	 */
	public static final int LINES = 40;

	/**
	 * Creates the failure, reading the output file as UTF-8. Output that is empty says so, and output that cannot be
	 * read says so and is attached to the failure as a suppressed exception.
	 *
	 * @param reason    what failed, such as {@code NeoForge installer failed with exit code 1}
	 * @param output    the file the process's standard output and error went to
	 * @param exception creates the failure from its message
	 * @param <E>       the failure's type
	 * @return the failure, for the caller to throw
	 */
	public static <E extends RuntimeException> @NotNull E failure(
			@NotNull String reason,
			@NotNull Path output,
			@NotNull Function<String, E> exception
	) {
		List<String> lines;
		try {
			lines = new String(Files.readAllBytes(output), StandardCharsets.UTF_8).lines().toList();
		} catch (IOException unreadable) {
			E failure = exception.apply(reason + "; its output " + output + " could not be read");
			failure.addSuppressed(unreadable);
			return failure;
		}

		if (lines.isEmpty()) return exception.apply(reason + "; it wrote no output to " + output);

		List<String> tail = lines.subList(Math.max(0, lines.size() - LINES), lines.size());

		return exception.apply(reason + "; last " + tail.size() + " of " + lines.size() + " lines of " + output + ":\n"
				+ String.join("\n", tail));
	}
}
