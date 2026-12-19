package me.whereareiam.anvil.agent.api.type;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Kind of Minecraft process hosting a platform agent. The agent protocol writes a role as its lower-case word.
 */
@RequiredArgsConstructor
public enum AgentRole {
	/**
	 * A Minecraft server process.
	 */
	SERVER("server"),
	/**
	 * A proxy process such as Velocity or BungeeCord.
	 */
	PROXY("proxy");

	private final String word;

	/**
	 * Returns the role's word in the agent protocol.
	 *
	 * @return {@code server} or {@code proxy}
	 */
	@JsonValue
	public @NotNull String word() {
		return word;
	}

	/**
	 * Reads a role from its word in the agent protocol.
	 *
	 * @param word {@code server} or {@code proxy}
	 * @return the role
	 * @throws IllegalArgumentException when the word names no role
	 */
	@JsonCreator
	public static @NotNull AgentRole of(@NotNull String word) {
		for (AgentRole role : values())
			if (role.word.equals(word)) return role;

		throw new IllegalArgumentException("Unknown agent role: " + word);
	}
}
