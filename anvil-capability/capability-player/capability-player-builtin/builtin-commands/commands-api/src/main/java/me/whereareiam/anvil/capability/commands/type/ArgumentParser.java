package me.whereareiam.anvil.capability.commands.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The parser of a command argument, as the server declares it by key: the Brigadier types, the Minecraft types whose
 * words the client's parsers read, and {@link #OTHER} for every other parser, such as a mod's, whose key the
 * {@code CommandTreeNode} keeps beside it.
 *
 * <pre>{@code
 * ArgumentParser parser = ArgumentParser.of(Key.of("brigadier", "string")); // STRING
 * ArgumentParser modded = ArgumentParser.of(Key.of("example", "colour"));   // OTHER
 * }</pre>
 */
@Getter
@RequiredArgsConstructor
public enum ArgumentParser {
	/**
	 * {@code brigadier:bool}: {@code true} or {@code false}.
	 */
	BOOL(Key.of("brigadier", "bool")),
	/**
	 * {@code brigadier:integer}: a whole number in the argument's range.
	 */
	INTEGER(Key.of("brigadier", "integer")),
	/**
	 * {@code brigadier:long}: a whole number in the argument's range.
	 */
	LONG(Key.of("brigadier", "long")),
	/**
	 * {@code brigadier:float}: a number in the argument's range.
	 */
	FLOAT(Key.of("brigadier", "float")),
	/**
	 * {@code brigadier:double}: a number in the argument's range.
	 */
	DOUBLE(Key.of("brigadier", "double")),
	/**
	 * {@code brigadier:string}: a word, a quoted phrase or the rest of the input, by its {@link StringArgumentMode}.
	 */
	STRING(Key.of("brigadier", "string")),
	/**
	 * {@code minecraft:message}: the rest of the input.
	 */
	MESSAGE(Key.minecraft("message")),
	/**
	 * {@code minecraft:block_pos}: three coordinates.
	 */
	BLOCK_POS(Key.minecraft("block_pos")),
	/**
	 * {@code minecraft:vec3}: three coordinates.
	 */
	VEC3(Key.minecraft("vec3")),
	/**
	 * {@code minecraft:column_pos}: two coordinates.
	 */
	COLUMN_POS(Key.minecraft("column_pos")),
	/**
	 * {@code minecraft:vec2}: two coordinates.
	 */
	VEC2(Key.minecraft("vec2")),
	/**
	 * {@code minecraft:rotation}: two angles.
	 */
	ROTATION(Key.minecraft("rotation")),
	/**
	 * {@code minecraft:entity}: a selector, a name or a UUID.
	 */
	ENTITY(Key.minecraft("entity")),
	/**
	 * {@code minecraft:game_profile}: a selector, a name or a UUID.
	 */
	GAME_PROFILE(Key.minecraft("game_profile")),
	/**
	 * {@code minecraft:score_holder}: a selector, a name or a UUID.
	 */
	SCORE_HOLDER(Key.minecraft("score_holder")),
	/**
	 * Any other parser, read as one word up to the next space outside quotes and brackets.
	 */
	OTHER(null);

	private static final Map<Key, ArgumentParser> BY_KEY = Arrays.stream(values())
			.filter(parser -> parser.key != null)
			.collect(Collectors.toUnmodifiableMap(ArgumentParser::key, Function.identity()));

	/**
	 * The parser's key, or {@code null} for {@link #OTHER}.
	 */
	private final @Nullable Key key;

	/**
	 * Returns the parser of a key.
	 *
	 * @param key the parser's key as the server declares it, such as {@code brigadier:string}
	 * @return the parser, or {@link #OTHER} for a key none of the others has
	 */
	public static @NotNull ArgumentParser of(@NotNull Key key) {
		return BY_KEY.getOrDefault(key, OTHER);
	}
}
