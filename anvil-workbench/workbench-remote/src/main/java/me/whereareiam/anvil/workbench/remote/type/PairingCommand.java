package me.whereareiam.anvil.workbench.remote.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A command that manages an engine's pairings, run from the workbench JAR on the engine's machine, by the word that
 * names it on the command line.
 *
 * <pre>{@code
 * java -jar anvil-workbench.jar add workstation 192.168.1.20:7400 4F2A9C01D3
 * java -jar anvil-workbench.jar default local
 * }</pre>
 */
@Getter
@RequiredArgsConstructor
public enum PairingCommand {
	/**
	 * Pairs with a workbench through the one-time code it printed.
	 */
	ADD("add"),
	/**
	 * Shows the pairings and marks the default.
	 */
	LIST("list"),
	/**
	 * Chooses the workbench runs use when nothing names one, or the engine's own machine.
	 */
	DEFAULT("default"),
	/**
	 * Forgets a pairing.
	 */
	REMOVE("remove");

	private static final Map<String, PairingCommand> BY_WORD = Arrays.stream(values())
			.collect(Collectors.toUnmodifiableMap(PairingCommand::word, Function.identity()));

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
	public static @NotNull Optional<PairingCommand> of(@NotNull String word) {
		return Optional.ofNullable(BY_WORD.get(word));
	}
}
