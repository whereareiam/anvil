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
 * An option of the workbench's own commands, by the text that names it on the command line; each takes the argument
 * that follows it.
 */
@Getter
@RequiredArgsConstructor
public enum ServerOption {
	/**
	 * The data directory, in place of {@code ANVIL_WORKBENCH_DATA} or {@code ~/.anvil-workbench}.
	 */
	DATA("--data"),
	/**
	 * The port to listen on, in place of the one {@code workbench.toml} sets.
	 */
	PORT("--port");

	private static final Map<String, ServerOption> BY_TEXT = Arrays.stream(values())
			.collect(Collectors.toUnmodifiableMap(ServerOption::text, Function.identity()));

	/**
	 * The text that names the option on the command line.
	 */
	private final @NotNull String text;

	/**
	 * Returns the option a text names.
	 *
	 * @param text one argument on the command line
	 * @return the option, or empty when the text names none
	 */
	public static @NotNull Optional<ServerOption> of(@NotNull String text) {
		return Optional.ofNullable(BY_TEXT.get(text));
	}
}
