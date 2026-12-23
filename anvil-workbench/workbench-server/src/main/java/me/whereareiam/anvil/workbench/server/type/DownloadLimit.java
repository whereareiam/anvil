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
 * The most a workbench's operator lets it download for any engine, by the word that names it in
 * {@code workbench.toml}. Within it, each engine's own download policy counts.
 */
@Getter
@RequiredArgsConstructor
public enum DownloadLimit {
	/**
	 * Whatever an engine asks for, including looking up again what the workbench keeps already.
	 */
	REFRESH("refresh"),
	/**
	 * What is missing, but nothing the workbench keeps already.
	 */
	MISSING("missing"),
	/**
	 * Nothing: engines use what the workbench keeps already.
	 */
	NONE("none");

	private static final Map<String, DownloadLimit> BY_WORD = Arrays.stream(values())
			.collect(Collectors.toUnmodifiableMap(DownloadLimit::word, Function.identity()));

	/**
	 * The word that names the limit in {@code workbench.toml}.
	 */
	private final @NotNull String word;

	/**
	 * Returns the limit a word names.
	 *
	 * @param word value of {@code downloads} in {@code workbench.toml}
	 * @return the limit, or empty when the word names none
	 */
	public static @NotNull Optional<DownloadLimit> of(@NotNull String word) {
		return Optional.ofNullable(BY_WORD.get(word));
	}
}
