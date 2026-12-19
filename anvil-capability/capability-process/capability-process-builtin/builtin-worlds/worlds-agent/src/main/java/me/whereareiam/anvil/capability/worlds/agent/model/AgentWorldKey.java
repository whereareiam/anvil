package me.whereareiam.anvil.capability.worlds.agent.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * The key of a world's level, read from the {@code namespace:path} text the agent channel carries it as.
 *
 * <pre>{@code
 * AgentWorldKey key = AgentWorldKey.of("minecraft:arena");
 * key.vanilla();   // true
 * key.path();      // "arena"
 * }</pre>
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AgentWorldKey {
	/**
	 * The namespace of Minecraft's own keys, in which a server names its plain-named worlds.
	 */
	public static final String MINECRAFT = "minecraft";

	/**
	 * The key's namespace, such as {@code minecraft}.
	 */
	@NotNull String namespace;
	/**
	 * The key's path in its namespace, such as {@code arena}.
	 */
	@NotNull String path;

	/**
	 * Reads a key from its {@code namespace:path} text.
	 *
	 * @param key the key's text, with its namespace
	 * @return the key
	 * @throws IllegalArgumentException when the text names no namespace
	 */
	public static @NotNull AgentWorldKey of(@NotNull String key) {
		int colon = key.indexOf(':');
		if (colon < 0) throw new IllegalArgumentException("A world key names its namespace: " + key);

		return new AgentWorldKey(key.substring(0, colon), key.substring(colon + 1));
	}

	/**
	 * Tells whether the key is in Minecraft's own namespace.
	 *
	 * @return whether the namespace is {@value #MINECRAFT}
	 */
	public boolean vanilla() {
		return namespace.equals(MINECRAFT);
	}

	/**
	 * Returns the key's {@code namespace:path} text.
	 *
	 * @return the text the agent channel carries the key as
	 */
	@Override
	public @NotNull String toString() {
		return namespace + ":" + path;
	}
}
