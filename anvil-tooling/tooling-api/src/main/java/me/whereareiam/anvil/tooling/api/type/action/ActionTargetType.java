package me.whereareiam.anvil.tooling.api.type.action;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Kinds of runtime targets that can expose tooling actions and observations.
 */
@Getter
@RequiredArgsConstructor
public enum ActionTargetType {
	/**
	 * The whole prepared environment.
	 */
	SCENARIO("scenario"),
	/**
	 * One current server or proxy process.
	 */
	PROCESS("process"),
	/**
	 * One registered simulated player.
	 */
	PLAYER("player");

	/**
	 * The word tooling clients and the terminal show for the constant.
	 */
	private final @NotNull String word;

	/**
	 * Finds the target type a word names, without regard to letter case.
	 *
	 * @param word the word, such as {@code process}
	 * @return the target type
	 * @throws IllegalArgumentException when no target type has the word
	 */
	public static @NotNull ActionTargetType of(@NotNull String word) {
		for (ActionTargetType type : values())
			if (type.word.equalsIgnoreCase(word)) return type;

		throw new IllegalArgumentException("Unknown action target type: " + word);
	}
}
