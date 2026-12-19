package me.whereareiam.anvil.capability.worlds.agent.type;

/**
 * The kind of a world, as the agent channel carries it: what its dimension is.
 */
public enum AgentWorldKind {
	/**
	 * A world like the overworld.
	 */
	OVERWORLD,
	/**
	 * A world like the nether.
	 */
	NETHER,
	/**
	 * A world like the end.
	 */
	END,
	/**
	 * A world of a dimension none of the vanilla ones is, which a server reports but never makes on request.
	 */
	CUSTOM
}
