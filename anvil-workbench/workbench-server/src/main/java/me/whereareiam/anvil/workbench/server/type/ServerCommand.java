package me.whereareiam.anvil.workbench.server.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A command the workbench JAR runs on the workbench's own machine, by the word that names it on the command line;
 * the JAR's other words are the engine's {@code PairingCommand}s.
 */
@Getter
@RequiredArgsConstructor
public enum ServerCommand {
	/**
	 * Serves engines until the workbench stops, the command the JAR runs without arguments.
	 */
	RUN("run"),
	/**
	 * Prints a one-time pairing code for the next engine.
	 */
	PAIR("pair");

	private static final Map<String, ServerCommand> BY_WORD = Arrays.stream(values())
			.collect(Collectors.toUnmodifiableMap(ServerCommand::word, Function.identity()));

	/**
	 * The word that names the command on the command line.
	 */
	private final @NotNull String word;

	/**
	 * Returns the command a word names.
	 *
	 * @param word first argument on the command line
	 * @return the command, or empty when the word names none
	 */
	public static @NotNull Optional<ServerCommand> of(@NotNull String word) {
		return Optional.ofNullable(BY_WORD.get(word));
	}
}
