package me.whereareiam.anvil.capability.worlds.agent.model;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldGenerator;
import me.whereareiam.anvil.capability.worlds.agent.type.AgentWorldKind;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A request to create a world, as the agent channel carries it.
 */
@Value
@Builder
@Jacksonized
public class AgentWorldCreation {
	/**
	 * The key of the new world's level, with its namespace.
	 */
	@NotNull String key;
	/**
	 * The world's kind, never {@link AgentWorldKind#CUSTOM}.
	 */
	@NotNull AgentWorldKind kind;
	/**
	 * The seed of the world's terrain, or {@code null} for one the server picks.
	 */
	@Nullable Long seed;
	/**
	 * How the world's terrain is generated.
	 */
	@NotNull AgentWorldGenerator generator;
}
