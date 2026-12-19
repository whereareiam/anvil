package me.whereareiam.anvil.player.api.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * A namespaced key, as the game names what its registries and resources hold: an entity type, a menu type, a
 * level, a sound, an item, a block, a cookie and every other entry the server names by key, such as
 * {@code minecraft:armor_stand}.
 *
 * <p>A key is checked once, when it is created: its namespace holds only lower-case letters, digits and
 * {@code _ - .}, and its path those and {@code /}, as the game requires. Text becomes a key through
 * {@link #parse(String)}, which reads a key without a namespace in the {@code minecraft} namespace, as the game
 * does; {@link #toString()} writes it back.</p>
 *
 * <pre>{@code
 * Key zombie = Key.minecraft("zombie");
 * Key parsed = Key.parse("zombie");          // minecraft:zombie
 * Key custom = Key.of("example", "lobby");   // example:lobby
 * }</pre>
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Key {
	/**
	 * Namespace of the game's own keys, which a key without a namespace is in.
	 */
	public static final String MINECRAFT = "minecraft";

	private static final char SEPARATOR = ':';

	/**
	 * The key's namespace, such as {@code minecraft}.
	 */
	@NotNull String namespace;
	/**
	 * The key's path within its namespace, such as {@code armor_stand}.
	 */
	@NotNull String path;

	/**
	 * Returns the key of a namespace and a path.
	 *
	 * @param namespace the namespace, such as {@code minecraft}
	 * @param path the path within the namespace, such as {@code block/stone}
	 * @return the key
	 * @throws IllegalArgumentException when the namespace or the path holds a character the game refuses
	 */
	public static @NotNull Key of(@NotNull String namespace, @NotNull String path) {
		if (namespace.isEmpty() || !valid(namespace, false))
			throw new IllegalArgumentException("Invalid key namespace '" + namespace + "' of path '" + path + "'");
		if (!valid(path, true)) throw new IllegalArgumentException("Invalid key path '" + path + "' in namespace '" + namespace + "'");

		return new Key(namespace, path);
	}

	/**
	 * Returns the key of one of the game's own entries.
	 *
	 * @param path the path, such as {@code text_display}
	 * @return the key in the {@code minecraft} namespace
	 * @throws IllegalArgumentException when the path holds a character the game refuses
	 */
	public static @NotNull Key minecraft(@NotNull String path) {
		return of(MINECRAFT, path);
	}

	/**
	 * Reads a key as the game writes it, its namespace and path separated by a colon; text without a colon is a
	 * path in the {@code minecraft} namespace.
	 *
	 * @param text the key, such as {@code minecraft:zombie} or {@code zombie}
	 * @return the key
	 * @throws IllegalArgumentException when the text is no valid key
	 */
	public static @NotNull Key parse(@NotNull String text) {
		int separator = text.indexOf(SEPARATOR);
		if (separator < 0) return minecraft(text);

		return of(text.substring(0, separator), text.substring(separator + 1));
	}

	private static boolean valid(String text, boolean path) {
		for (int index = 0; index < text.length(); index++) {
			char character = text.charAt(index);
			boolean allowed = character >= 'a' && character <= 'z' || character >= '0' && character <= '9'
					|| character == '_' || character == '-' || character == '.' || path && character == '/';
			if (!allowed) return false;
		}

		return true;
	}

	/**
	 * Returns the key as the game writes it, its namespace and path separated by a colon.
	 *
	 * @return the key, such as {@code minecraft:armor_stand}
	 */
	@Override
	public @NotNull String toString() {
		return namespace + SEPARATOR + path;
	}
}
